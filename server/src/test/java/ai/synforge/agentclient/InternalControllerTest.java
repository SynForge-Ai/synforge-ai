package ai.synforge.agentclient;

import static ai.synforge.agentclient.ContractSchemas.assertValid;
import static org.assertj.core.api.Assertions.assertThat;

import ai.synforge.common.port.ActivityType;
import ai.synforge.common.port.ApprovalRequests;
import ai.synforge.common.port.BudgetService.Level;
import ai.synforge.common.port.JobPayloads;
import ai.synforge.common.port.JobQueue;
import ai.synforge.common.port.RunContextReader.Guidance;
import ai.synforge.common.port.RunContextReader.RunContext;
import ai.synforge.common.port.RunContextReader.Signals;
import ai.synforge.common.port.Stage;
import ai.synforge.common.port.fake.platform.FakeActivityLog;
import ai.synforge.common.port.fake.platform.FakeApprovalRequests;
import ai.synforge.common.port.fake.platform.FakeBudgetService;
import ai.synforge.common.port.fake.platform.FakeJobQueue;
import ai.synforge.common.port.fake.platform.FakePlatformConfig;
import ai.synforge.common.port.fake.platform.FakeRunContextReader;
import ai.synforge.common.port.fake.platform.FakeTaskMessages;
import ai.synforge.common.port.fake.platform.SampleRuns;
import ai.synforge.security.SecurityConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@WebMvcTest(controllers = InternalController.class, properties = "synforge.fake.platform=true")
@Import({InternalSecurityConfig.class, SecurityConfig.class, InternalService.class, AgentTokens.class,
    FakePlatformConfig.class})
@ActiveProfiles("ci")
class InternalControllerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Duration VALID = Duration.ofMinutes(5);

    record Reply(int status, String body) {
        JsonNode json() {
            try {
                return JSON.readTree(body);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
    }

    @Autowired MockMvc mvc;
    @Autowired AgentTokens tokens;
    @Autowired FakeRunContextReader runs;
    @Autowired FakeBudgetService budget;
    @Autowired FakeApprovalRequests approvals;
    @Autowired FakeTaskMessages messages;
    @Autowired FakeActivityLog activity;
    @Autowired FakeJobQueue jobs;

    private final RunContext run = SampleRuns.create();
    private final UUID employee = run.participants().getFirst().employeeId();
    private String token;

    @BeforeEach
    void startRun() {
        runs.put(run);
        jobs.enqueue(JobQueue.Request.of(run.workspaceId(), new JobPayloads.TaskRun(run.runId()), null));
        JobQueue.Job job = jobs.claim("worker").orElseThrow();
        token = tokens.issueRun(run.workspaceId(), run.runId(), job.id(), job.fence(), VALID);
    }

    // Tokens

    @ParameterizedTest
    @ValueSource(strings = {"/internal/budget/reserve", "/internal/budget/settle", "/internal/events", "/internal/x"})
    void refusesCallsWithoutAValidToken(String path) throws Exception {
        for (String bad : new String[] {null, "", "a.b.c", token + "x", token.substring(1)}) {
            Reply reply = post(path, bad, key("k"), "{}");
            assertThat(reply.status()).isEqualTo(401);
            assertError(reply, "UNAUTHENTICATED");
        }
    }

    @Test
    @WithMockUser
    void refusesAUserSession() throws Exception {
        assertThat(post("/internal/budget/reserve", null, key("k"), reserveBody(List.of())).status()).isEqualTo(401);
    }

    @Test
    void aTokenOpensNothingOutsideTheInternalApi() throws Exception {
        assertThat(post("/api/v1/tasks", token, key("k"), "{}").status()).isIn(401, 403);
    }

    @Test
    void aServiceTokenCannotReportEvents() throws Exception {
        String service = tokens.issueService(run.workspaceId(), AgentToken.Purpose.DRAFT, VALID);
        assertThat(post("/internal/events", service, "k", stageBody(employee)).status()).isEqualTo(401);
    }

    @Test
    void aTokenOfAnotherWorkspaceCannotUseTheRun() throws Exception {
        String other = tokens.issueRun(UUID.randomUUID(), run.runId(), UUID.randomUUID(), 1, VALID);
        assertThat(post("/internal/budget/reserve", other, key("k"), reserveBody(List.of())).status()).isEqualTo(401);
        assertThat(post("/internal/events", other, key("e"), stageBody(employee)).status()).isEqualTo(401);
        assertThat(activity.events(run.runId())).isEmpty();
    }

    // Idempotency

    @Test
    void answersARepeatedCallOnceAndRefusesAChangedOne() throws Exception {
        String body = reserveBody(List.of());
        Reply first = post("/internal/budget/reserve", token, key("k"), body);
        Reply second = post("/internal/budget/reserve", token, key("k"), body);

        assertThat(first.status()).isEqualTo(200);
        assertThat(second).isEqualTo(first);
        Reply changed = post("/internal/budget/reserve", token, key("k"), body.replace("\"coder\"", "\"planner\""));
        assertThat(changed.status()).isEqualTo(409);
        assertError(changed, "DUPLICATE");
        assertThat(post("/internal/budget/settle", token, key("k"), settleBody(UUID.randomUUID())).status())
                .isEqualTo(409);
    }

    @Test
    void needsAKeyThatStartsWithTheRunId() throws Exception {
        for (String bad : new String[] {null, " ", "other", run.runId() + "x".repeat(200)}) {
            Reply reply = post("/internal/budget/reserve", token, bad, reserveBody(List.of()));
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.json().at("/error/details/0/field").asText()).isEqualTo("Idempotency-Key");
        }
    }

    // Budget

    @Test
    void reservesAndSettles() throws Exception {
        Reply reserved = post("/internal/budget/reserve", token, key("r"), reserveBody(List.of()));
        assertValid("ReserveResponse", reserved.body());
        // 100 input and 10 output tokens of the fake model.
        assertThat(reserved.json().path("reservedMicroUsd").asLong()).isEqualTo(150);

        UUID id = UUID.fromString(reserved.json().path("reservationId").asText());
        Reply settled = post("/internal/budget/settle", token, key("s"), settleBody(id));
        assertThat(settled.status()).isEqualTo(200);
        assertValid("SettleResponse", settled.body());
        assertThat(settled.json().path("costMicroUsd").asLong()).isEqualTo(105);
        assertThat(budget.spent(Level.EMPLOYEE, employee)).isEqualTo(105);
    }

    @Test
    void asksForApprovalOverTheLimit() throws Exception {
        budget.setLimit(Level.RUN, run.runId(), 149);
        Reply reply = post("/internal/budget/reserve", token, key("r"), reserveBody(List.of()));

        assertValid("ReserveResponse", reply.body());
        UUID approval = UUID.fromString(reply.json().path("approvalId").asText());
        assertThat(approvals.status(approval)).isEqualTo(ApprovalRequests.Status.PENDING);
    }

    @Test
    void haltsAStoppedRunBeforeSpending() throws Exception {
        var nobody = Set.<UUID>of();
        Map<Signals, String> cases = Map.of(
                new Signals(true, true, false, nobody, List.of()), "cancel",
                new Signals(false, true, false, nobody, List.of()), "pause",
                new Signals(false, false, true, nobody, List.of()), "pause",
                new Signals(false, false, false, Set.of(employee), List.of()), "pause");
        budget.setLimit(Level.RUN, run.runId(), 0);
        int i = 0;
        for (var entry : cases.entrySet()) {
            runs.setSignals(run.runId(), entry.getKey());
            Reply reply = post("/internal/budget/reserve", token, key("r" + i++), reserveBody(List.of()));
            assertValid("ReserveResponse", reply.body());
            assertThat(reply.json().path("action").asText()).isEqualTo(entry.getValue());
        }
    }

    @Test
    void passesGuidanceAndMarksItOnceApplied() throws Exception {
        UUID message = messages.addGuidance(run.taskId());
        runs.setSignals(run.runId(), new Signals(
                false, false, false, Set.of(), List.of(new Guidance(message, "Keep it small"))));

        Reply first = post("/internal/budget/reserve", token, key("1"), reserveBody(List.of()));
        assertValid("ReserveResponse", first.body());
        assertThat(first.json().at("/guidance/0/body").asText()).isEqualTo("Keep it small");
        assertThat(messages.isConsumed(message)).isFalse();

        post("/internal/budget/reserve", token, key("2"), reserveBody(List.of(message)));
        assertThat(messages.isConsumed(message)).isTrue();

        UUID foreign = messages.addGuidance(UUID.randomUUID());
        assertThat(post("/internal/budget/reserve", token, key("3"), reserveBody(List.of(foreign))).status())
                .isEqualTo(400);
        assertThat(messages.isConsumed(foreign)).isFalse();
    }

    @Test
    void refusesARunWhoseContractIsNoLongerApproved() throws Exception {
        runs.withdrawApproval(run.runId());
        Reply reply = post("/internal/budget/reserve", token, key("r"), reserveBody(List.of()));
        assertThat(reply.status()).isEqualTo(409);
        assertError(reply, "INVALID_STATE");
    }

    @Test
    void reservesForADraftAndRefusesOverTheWorkspaceLimit() throws Exception {
        String service = tokens.issueService(run.workspaceId(), AgentToken.Purpose.DRAFT, VALID);
        String body = reserveBody(List.of()).replace("\"" + employee + "\"", "null");

        assertValid("ReserveResponse", post("/internal/budget/reserve", service, "draft-1", body).body());
        assertThat(post("/internal/budget/reserve", service, "draft-2", reserveBody(List.of())).status())
                .isEqualTo(400);

        budget.setLimit(Level.WORKSPACE, run.workspaceId(), 200);
        Reply over = post("/internal/budget/reserve", service, "draft-3", body);
        assertThat(over.status()).isEqualTo(422);
        assertError(over, "BUDGET_EXCEEDED");
        // Not remembered: the same call works once the limit is raised.
        budget.setLimit(Level.WORKSPACE, run.workspaceId(), 10_000);
        assertThat(post("/internal/budget/reserve", service, "draft-3", body).status()).isEqualTo(200);
    }

    @Test
    void refusesInvalidBodies() throws Exception {
        String valid = reserveBody(List.of());
        assertValid("ReserveRequest", valid);
        for (String bad : new String[] {
            "", "null", "[]", "{", valid + "{}",
            valid.replace("{", "{\"extra\":1,"),
            valid.replace("\"model\":\"fake\",", ""),
            valid.replace("\"model\":\"fake\"", "\"model\":\"unpriced\""),
            valid.replace("\"model\":\"fake\"", "\"model\":5"),
            valid.replace("\"coder\"", "\"boss\""),
            valid.replace(":100,", ":-1,"), valid.replace(":100,", ":\"100\","), valid.replace(":100,", ":1.5,"),
            valid.replace(":100,", ":9223372036854775807,"),
            valid.replace(employee.toString(), UUID.randomUUID().toString()),
            valid.replace("\"" + employee + "\"", "null")}) {
            Reply reply = post("/internal/budget/reserve", token, key("bad"), bad);
            assertThat(reply.status()).as(bad).isEqualTo(400);
            assertError(reply, "VALIDATION_FAILED");
        }
        assertThat(post("/internal/budget/reserve", token, key("big"), " ".repeat(1024 * 1024 + 1)).status())
                .isEqualTo(400);
    }

    @Test
    void refusesToSettleAnUnknownReservation() throws Exception {
        Reply reply = post("/internal/budget/settle", token, key("s"), settleBody(UUID.randomUUID()));
        assertThat(reply.status()).isEqualTo(404);
        assertError(reply, "NOT_FOUND");
    }

    /** Knowing the ID of a reservation is not enough to settle it. */
    @Test
    void refusesToSettleTheReservationOfAnotherRunOrWorkspace() throws Exception {
        Reply reserved = post("/internal/budget/reserve", token, key("r"), reserveBody(List.of()));
        String id = reserved.body().replaceAll(".*\"reservationId\":\"([^\"]+)\".*", "$1");
        UUID otherRun = UUID.randomUUID();
        String sameWorkspace = tokens.issueRun(run.workspaceId(), otherRun, UUID.randomUUID(), 1, VALID);
        String otherWorkspace = tokens.issueRun(UUID.randomUUID(), run.runId(), UUID.randomUUID(), 1, VALID);
        String draft = tokens.issueService(run.workspaceId(), AgentToken.Purpose.DRAFT, VALID);

        for (Reply reply : List.of(
                post("/internal/budget/settle", sameWorkspace, otherRun + ":s", settleBody(UUID.fromString(id))),
                post("/internal/budget/settle", otherWorkspace, key("other"), settleBody(UUID.fromString(id))),
                post("/internal/budget/settle", draft, "draft", settleBody(UUID.fromString(id))))) {
            assertThat(reply.status()).isEqualTo(404);
            assertError(reply, "NOT_FOUND");
        }
        assertThat(budget.spent(Level.EMPLOYEE, employee)).isZero();
        assertThat(post("/internal/budget/settle", token, key("s"), settleBody(UUID.fromString(id))).status())
                .isEqualTo(200);
    }

    // Events

    @Test
    void recordsProgressWithoutSecrets() throws Exception {
        assertThat(post("/internal/events", token, key("1"), stageBody(employee)).status()).isEqualTo(204);
        String step = """
                {"type":"step.summary","employeeId":"%s","stage":"code",
                 "payload":{"stepSeq":3,"summary":"Used sk-abcdef123456","status":"completed"}}"""
                .formatted(employee);
        assertValid("AgentEvent", step);
        assertThat(post("/internal/events", token, key("2"), step)).isEqualTo(new Reply(204, ""));
        post("/internal/events", token, key("2"), step);

        assertThat(activity.events(run.runId())).containsExactly(
                new FakeActivityLog.Event(run.runId(), 1, employee, ActivityType.STAGE_CHANGED, Stage.CODE,
                        Map.of("status", "active")),
                new FakeActivityLog.Event(run.runId(), 2, employee, ActivityType.STEP_SUMMARY, Stage.CODE,
                        Map.of("stepSeq", 3, "summary", "Used [redacted]", "status", "completed")));
    }

    @Test
    void refusesEventsOfAStaleWorker() throws Exception {
        String stale = tokens.issueRun(run.workspaceId(), run.runId(), UUID.randomUUID(), 1, VALID);
        Reply reply = post("/internal/events", stale, key("e"), stageBody(employee));
        assertThat(reply.status()).isEqualTo(409);
        assertThat(activity.events(run.runId())).isEmpty();
    }

    @Test
    void refusesEventsThatPythonMayNotReport() throws Exception {
        String passed = """
                {"type":"check.completed","employeeId":"%s","stage":"test","payload":{}}""".formatted(employee);
        assertThat(post("/internal/events", token, key("1"), passed).status()).isEqualTo(400);
        assertThat(post("/internal/events", token, key("2"), stageBody(UUID.randomUUID())).status()).isEqualTo(400);
        assertThat(activity.events(run.runId())).isEmpty();
    }

    /** Never answer "stored" for something that is not. */
    @Test
    void refusesEventsThatNothingHandlesYet() throws Exception {
        for (String event : new String[] {
            """
            {"type":"graph.stopped","payload":{"outcome":"finished"}}""",
            """
            {"type":"handoff.created","employeeId":"%s","stage":"test","payload":%s}"""
                    .formatted(employee, ContractSchemas.fixture("handoff"))}) {
            assertValid("AgentEvent", event);
            Reply reply = post("/internal/events", token, key("e"), event);
            assertThat(reply.status()).isEqualTo(409);
            assertError(reply, "INVALID_STATE");
        }
    }

    private String key(String suffix) {
        return run.runId() + ":" + suffix;
    }

    private String reserveBody(List<UUID> applied) throws Exception {
        return """
                {"employeeId":"%s","purpose":"coder","model":"fake","estimatedInputTokens":100,"maxOutputTokens":10,\
                "appliedGuidanceIds":%s}""".formatted(employee, JSON.writeValueAsString(applied));
    }

    private static String settleBody(UUID reservation) {
        String body = """
                {"reservationId":"%s","model":"fake","inputTokens":90,"outputTokens":3,"providerRequestId":null,\
                "promptVersion":"software_engineer.v1"}""".formatted(reservation);
        assertValid("SettleRequest", body);
        return body;
    }

    private static String stageBody(UUID employee) {
        String body = """
                {"type":"stage.changed","employeeId":"%s","stage":"code"}""".formatted(employee);
        assertValid("AgentEvent", body);
        return body;
    }

    private static void assertError(Reply reply, String code) {
        assertValid("Error", reply.body());
        assertThat(reply.json().at("/error/code").asText()).isEqualTo(code);
    }

    private Reply post(String path, String bearer, String key, String body) throws Exception {
        var request = MockMvcRequestBuilders.post(path).contentType("application/json").content(body);
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        var response = mvc.perform(request).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString());
    }
}
