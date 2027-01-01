package ai.synforge.agentclient;

import ai.synforge.agentclient.InternalApi.AgentEvent;
import ai.synforge.agentclient.InternalApi.ApprovalRequired;
import ai.synforge.agentclient.InternalApi.FindingRaised;
import ai.synforge.agentclient.InternalApi.GraphStopped;
import ai.synforge.agentclient.InternalApi.Guidance;
import ai.synforge.agentclient.InternalApi.Halted;
import ai.synforge.agentclient.InternalApi.HandoffCreated;
import ai.synforge.agentclient.InternalApi.ReserveRequest;
import ai.synforge.agentclient.InternalApi.Reserved;
import ai.synforge.agentclient.InternalApi.SettleRequest;
import ai.synforge.agentclient.InternalApi.SettleResponse;
import ai.synforge.agentclient.InternalApi.StageChanged;
import ai.synforge.agentclient.InternalApi.StepSummary;
import ai.synforge.agentclient.InternalApiException.Code;
import ai.synforge.common.port.ActivityLog;
import ai.synforge.common.port.ActivityType;
import ai.synforge.common.port.ApprovalRequests;
import ai.synforge.common.port.BudgetService;
import ai.synforge.common.port.PortException;
import ai.synforge.common.port.RunContextReader;
import ai.synforge.common.port.RunContextReader.RunContext;
import ai.synforge.common.port.RunContextReader.Signals;
import ai.synforge.common.port.Stage;
import ai.synforge.common.port.TaskMessages;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/** Answers the agent service. The workspace, run and job always come from its token. */
@Service
@EnableConfigurationProperties(AgentPrices.class)
class InternalService {

    private final RunContextReader runs;
    private final BudgetService budget;
    private final ApprovalRequests approvals;
    private final TaskMessages messages;
    private final ActivityLog activity;
    private final AgentPrices prices;

    // Lazy, so that the server starts while no real implementation of the platform ports exists.
    InternalService(
            @Lazy RunContextReader runs, @Lazy BudgetService budget, @Lazy ApprovalRequests approvals,
            @Lazy TaskMessages messages, @Lazy ActivityLog activity, AgentPrices prices) {
        this.runs = runs;
        this.budget = budget;
        this.approvals = approvals;
        this.messages = messages;
        this.activity = activity;
        this.prices = prices;
    }

    /** Run control comes before money: a stopped run must not reserve anything (D-19). */
    Object reserve(AgentToken token, ReserveRequest request) {
        long estimate = cost(request.model(), request.estimatedInputTokens(), request.maxOutputTokens());
        return switch (token) {
            case AgentToken.Run run -> reserveForRun(run, request, estimate);
            case AgentToken.Service call -> reserveForService(call, request, estimate);
        };
    }

    private Object reserveForRun(AgentToken.Run token, ReserveRequest request, long estimate) {
        RunContext run = participantRun(token, request.employeeId());
        if (!request.appliedGuidanceIds().isEmpty()) {
            try {
                messages.markConsumed(run.taskId(), request.appliedGuidanceIds());
            } catch (PortException e) {
                if (e.code() != PortException.Code.NOT_FOUND) {
                    throw e;
                }
                throw InternalApiException.invalid("appliedGuidanceIds", "is not guidance of this task");
            }
        }
        Signals signals = runs.signals(token.runId());
        if (signals.cancelled()) {
            return Halted.CANCEL;
        }
        if (signals.paused() || signals.workspaceStopped()
                || signals.pausedEmployees().contains(request.employeeId())) {
            return Halted.PAUSE;
        }
        var scope = new BudgetService.Scope(token.workspaceId(), request.employeeId(), token.runId());
        return switch (budget.reserve(scope, estimate)) {
            case BudgetService.Reserved reserved -> new Reserved(
                    reserved.reservationId(), reserved.reservedMicro(),
                    signals.guidance().stream().map(g -> new Guidance(g.messageId(), g.body())).toList());
            case BudgetService.LimitReached limit -> new ApprovalRequired(
                    approvals.requestBudget(token.runId(), request.employeeId(), limit.level(), estimate));
        };
    }

    private Object reserveForService(AgentToken.Service token, ReserveRequest request, long estimate) {
        if (request.employeeId() != null) {
            throw InternalApiException.invalid("employeeId", "must be null for a draft or briefing");
        }
        if (!request.appliedGuidanceIds().isEmpty()) {
            throw InternalApiException.invalid("appliedGuidanceIds", "must be empty for a draft or briefing");
        }
        return switch (budget.reserve(new BudgetService.Scope(token.workspaceId(), null, null), estimate)) {
            case BudgetService.Reserved reserved ->
                    new Reserved(reserved.reservationId(), reserved.reservedMicro(), List.of());
            case BudgetService.LimitReached limit ->
                    throw new InternalApiException(Code.BUDGET_EXCEEDED, "The spending limit is reached.");
        };
    }

    /** Also allowed for a stopped run, because the money is already spent. */
    SettleResponse settle(AgentToken token, SettleRequest request) {
        UUID runId = token instanceof AgentToken.Run run ? run.runId() : null;
        var scope = new BudgetService.Scope(token.workspaceId(), null, runId);
        long cost = cost(request.model(), request.inputTokens(), request.outputTokens());
        budget.settle(scope, request.reservationId(), cost, new BudgetService.Usage(
                request.model(), request.providerRequestId(), request.inputTokens(), request.outputTokens(), 0));
        return new SettleResponse(cost);
    }

    void report(AgentToken.Run token, AgentEvent event) {
        switch (event) {
            case StageChanged change -> append(
                    token, change.employeeId(), ActivityType.STAGE_CHANGED, change.stage(),
                    Map.of("status", "active"));
            case StepSummary step -> append(
                    token, step.employeeId(), ActivityType.STEP_SUMMARY, step.stage(), Map.of(
                            "stepSeq", step.payload().stepSeq(),
                            "summary", Redactor.redact(step.payload().summary()),
                            "status", step.payload().status() == StepSummary.Status.FAILED ? "failed" : "completed"));
            // Refused rather than answered with "stored": nothing stores or acts on these before Phases 3 and 4.
            case HandoffCreated handoff -> throw notSupported();
            case FindingRaised finding -> throw notSupported();
            case GraphStopped stopped -> throw notSupported();
        }
    }

    private void append(
            AgentToken.Run token, UUID employeeId, ActivityType type, Stage stage, Map<String, Object> payload) {
        participantRun(token, employeeId);
        activity.append(token.runId(), employeeId, type, stage, payload, token.jobId(), token.fence());
    }

    private RunContext participantRun(AgentToken.Run token, UUID employeeId) {
        RunContext run = runs.context(token.runId());
        if (!run.workspaceId().equals(token.workspaceId())) {
            throw InternalApiException.unauthenticated();
        }
        if (run.participants().stream().noneMatch(p -> p.employeeId().equals(employeeId))) {
            throw InternalApiException.invalid("employeeId", "does not take part in this run");
        }
        return run;
    }

    private long cost(String model, long inputTokens, long outputTokens) {
        OptionalLong cost;
        try {
            cost = prices.costMicro(model, inputTokens, outputTokens);
        } catch (ArithmeticException e) {
            throw InternalApiException.invalid("tokens", "are too many");
        }
        return cost.orElseThrow(() -> InternalApiException.invalid("model", "has no price"));
    }

    private static InternalApiException notSupported() {
        return new InternalApiException(Code.INVALID_STATE, "This event is not supported yet.");
    }
}
