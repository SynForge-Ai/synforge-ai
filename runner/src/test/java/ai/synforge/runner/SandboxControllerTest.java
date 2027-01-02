package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ai.synforge.runner.ExecService.ExecResult;
import ai.synforge.runner.ExecService.Stack;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@WebMvcTest(SandboxController.class)
@ActiveProfiles("local")
class SandboxControllerTest {

    private static final UUID ID = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @MockitoBean ExecService service;

    /** Every operation of the contract exists, and nothing else does. */
    @Test
    @SuppressWarnings("unchecked")
    void servesExactlyTheContract() {
        Set<String> expected = new HashSet<>();
        ((Map<String, Map<String, Object>>) RunnerContract.SPEC.get("paths")).forEach((path, operations) ->
                operations.keySet().stream().filter(name -> !name.equals("parameters"))
                        .forEach(method -> expected.add(method.toUpperCase() + " " + path)));
        Set<String> actual = new HashSet<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (handler.getBeanType() == SandboxController.class) {
                mapping.getMethodsCondition().getMethods().forEach(method ->
                        actual.add(method + " " + mapping.getPatternValues().iterator().next()));
            }
        });
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void createsASandboxForEveryStack() throws Exception {
        for (Stack stack : Stack.values()) {
            given(service.create(stack)).willReturn(ID);
            String request = "{\"stack\":\"" + stack.name().toLowerCase() + "\"}";
            RunnerContract.assertValid("CreateSandboxRequest", request);

            var response = send(post("/sandboxes").contentType("application/json").content(request));

            assertThat(response.getStatus()).isEqualTo(201);
            RunnerContract.assertValid("Sandbox", response.getContentAsString());
        }
    }

    @Test
    void returnsTheResultOfACommandThatTimedOut() throws Exception {
        given(service.exec(ID, "npm test", Duration.ofSeconds(300))).willReturn(
                new ExecResult(null, true, false, new OutputLimiter.Output("é", false, 2), 300_000));

        var response = exec("{\"command\":\"npm test\",\"timeoutSeconds\":300}");

        assertThat(response.getStatus()).isEqualTo(200);
        RunnerContract.assertValid("ExecResult", response.getContentAsString());
        assertThat(response.getContentAsString()).contains("\"exitCode\":null", "\"timedOut\":true");
    }

    @Test
    void refusesInvalidRequests() throws Exception {
        for (String body : new String[] {"", "{", "{}", "{\"stack\":null}", "{\"stack\":\"ruby\"}"}) {
            assertError(send(post("/sandboxes").contentType("application/json").content(body)), 400);
        }
        assertError(exec("{\"command\":5"), 400);
        assertError(send(get("/sandboxes/not-a-uuid/diff")), 400);
    }

    @Test
    void givesEveryFailureItsOwnStatus() throws Exception {
        for (var failure : Map.of(
                new IllegalArgumentException("timeout"), 400,
                new UnknownSandboxException(), 404,
                new IllegalStateException("busy"), 409,
                new DiffException("too large"), 422,
                new SandboxException("docker failed: secret detail"), 503).entrySet()) {
            given(service.diff(ID)).willThrow(failure.getKey());

            var response = send(get("/sandboxes/" + ID + "/diff"));

            assertError(response, failure.getValue());
            assertThat(response.getContentAsString()).doesNotContain("secret detail");
            org.mockito.Mockito.reset(service);
        }
    }

    @Test
    void destroys() throws Exception {
        assertThat(send(delete("/sandboxes/" + ID)).getStatus()).isEqualTo(204);
        verify(service).destroy(ID);
    }

    private MockHttpServletResponse exec(String body) throws Exception {
        return send(post("/sandboxes/" + ID + "/exec").contentType("application/json").content(body));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request).andReturn().getResponse();
        response.setCharacterEncoding("UTF-8");
        return response;
    }

    private static void assertError(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        RunnerContract.assertValid("Error", response.getContentAsString());
    }
}
