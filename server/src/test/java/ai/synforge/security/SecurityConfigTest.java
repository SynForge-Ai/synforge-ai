package ai.synforge.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.synforge.common.ErrorHandler;
import ai.synforge.common.Ids;
import ai.synforge.security.SessionFilter.SessionPrincipal;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = SecurityConfigTest.SecuredProbeController.class,
        properties = "synforge.app-base-url=http://localhost:5173")
@Import({
    SecurityConfig.class,
    ErrorHandler.class,
    SecurityConfigTest.TestBeans.class,
    SecurityConfigTest.SecuredProbeController.class
})
class SecurityConfigTest {

    private static final String VALID_TOKEN = "valid-session-token";
    private static final UUID USER_ID = Ids.newId();
    private static final UUID SESSION_ID = Ids.newId();

    @TestConfiguration
    static class TestBeans {
        @Bean
        SessionFilter sessionFilter() {
            String validHash = SessionFilter.hashToken(VALID_TOKEN);
            return new SessionFilter(tokenHash -> validHash.equals(tokenHash)
                    ? Optional.of(new SessionPrincipal(SESSION_ID, USER_ID, "krishna@synforge.ai"))
                    : Optional.empty());
        }

        @Bean
        RateLimiter rateLimiter() {
            return new RateLimiter(null, Clock.systemUTC());
        }
    }

    @RestController
    static class SecuredProbeController {
        @GetMapping("/api/v1/probe/me")
        Map<String, String> me(@AuthenticationPrincipal SessionPrincipal principal) {
            return Map.of("userId", principal.userId().toString());
        }

        @PostMapping("/api/v1/probe/mutate")
        Map<String, String> mutate() {
            return Map.of("ok", "true");
        }
    }

    @Autowired
    MockMvc mockMvc;

    @Test
    void unauthenticatedRequestReturns401WithSection144ShapeAndSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/v1/probe/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().exists(SessionFilter.REQUEST_ID_HEADER))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }

    @Test
    void sessionCookieAuthenticatesAndCsrfCookieProtectsMutations() throws Exception {
        Cookie sessionCookie = new Cookie(SessionFilter.SESSION_COOKIE, VALID_TOKEN);

        MvcResult getResult = mockMvc.perform(get("/api/v1/probe/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
                .andReturn();

        Cookie xsrfCookie = getResult.getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(post("/api/v1/probe/mutate").cookie(sessionCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CSRF_FAILED"));

        mockMvc.perform(post("/api/v1/probe/mutate")
                        .cookie(sessionCookie, xsrfCookie)
                        .header("X-CSRF-Token", xsrfCookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value("true"));
    }

    @Test
    void corsAllowsConfiguredOriginAndRejectsUnknownOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/probe/me")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        mockMvc.perform(options("/api/v1/probe/me")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @org.springframework.test.annotation.DirtiesContext(
            methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.BEFORE_METHOD)
    void rateLimiterReturns429WithRetryAfterWhenExceeded() throws Exception {
        Cookie sessionCookie = new Cookie(SessionFilter.SESSION_COOKIE, VALID_TOKEN);
        for (int i = 0; i < RateLimiter.GENERAL_API_LIMIT_PER_MINUTE; i++) {
            mockMvc.perform(get("/api/v1/probe/me").cookie(sessionCookie))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/probe/me").cookie(sessionCookie))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.requestId").isNotEmpty());
    }
}
