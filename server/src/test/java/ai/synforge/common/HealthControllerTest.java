package ai.synforge.common;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.synforge.controlroom.HealthService;
import ai.synforge.controlroom.HealthService.ReadinessReport;
import ai.synforge.security.SecurityConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
@Import(SecurityConfig.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    void liveReturnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health/live"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void readyReturnsOkWhenDependenciesAreUp() throws Exception {
        when(healthService.checkReadiness())
                .thenReturn(new ReadinessReport("UP", true, Map.of("database", "UP", "redis", "UP")));

        mockMvc.perform(get("/api/v1/health/ready"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.checks.database").value("UP"))
                .andExpect(jsonPath("$.checks.redis").value("UP"));
    }

    @Test
    void readyReturnsServiceUnavailableWhenDependencyIsDown() throws Exception {
        when(healthService.checkReadiness())
                .thenReturn(new ReadinessReport("DOWN", false, Map.of("database", "DOWN", "redis", "UP")));

        mockMvc.perform(get("/api/v1/health/ready"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.checks.database").value("DOWN"))
                .andExpect(jsonPath("$.checks.redis").value("UP"));
    }

    @Test
    void nonHealthEndpointIsDeniedByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }
}
