package ai.synforge.security;

import ai.synforge.common.ApiError;
import ai.synforge.common.ApiError.Code;
import ai.synforge.common.ErrorHandler;
import ai.synforge.security.SessionFilter.SessionPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Browser &amp; public API security chain ({@code @Order(2)}, after {@code agentclient.InternalSecurityConfig}
 * {@code @Order(1)} for {@code /internal/**}). Configures sessions, {@code XSRF-TOKEN} CSRF protection, strict CORS,
 * security headers, rate limiting, and §14.4 JSON error responses.
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

    @Bean
    @ConditionalOnBean(JdbcTemplate.class)
    SessionFilter sessionFilter(JdbcTemplate jdbc) {
        return new SessionFilter(jdbc);
    }

    @Bean
    @ConditionalOnBean(SessionFilter.class)
    FilterRegistrationBean<SessionFilter> disableSessionFilterAutoRegistration(SessionFilter filter) {
        FilterRegistrationBean<SessionFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<SessionFilter> sessionFilterProvider,
            ObjectProvider<RateLimiter> rateLimiterProvider,
            ObjectMapper objectMapper,
            @Value("${synforge.app-base-url:http://localhost:5173}") String appBaseUrl)
            throws Exception {

        CookieCsrfTokenRepository csrfRepo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepo.setCookieName("XSRF-TOKEN");
        csrfRepo.setHeaderName("X-CSRF-Token");
        csrfRepo.setCookieCustomizer(cookie -> cookie.sameSite("Lax").path("/"));

        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null);

        http
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(cors -> cors.configurationSource(corsConfigurationSource(appBaseUrl)))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepo)
                        .csrfTokenRequestHandler(csrfHandler)
                        .ignoringRequestMatchers("/api/v1/webhooks/github", "/api/v1/auth/email/**"))
                .headers(headers -> headers
                        .contentTypeOptions(opt -> {})
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(ref -> ref.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/health/live", "/api/v1/health/ready").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/github").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/oauth/**", "/api/v1/auth/*/callback").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/email/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, request, objectMapper, Code.UNAUTHENTICATED, "Authentication required."))
                        .accessDeniedHandler((request, response, ex) -> {
                            if (ex instanceof CsrfException) {
                                writeError(response, request, objectMapper, Code.CSRF_FAILED,
                                        "Invalid or missing CSRF token.");
                            } else {
                                writeError(response, request, objectMapper, Code.FORBIDDEN,
                                        "You do not have permission to perform this action.");
                            }
                        }));

        SessionFilter sessionFilter = sessionFilterProvider.getIfAvailable();
        if (sessionFilter != null) {
            http.addFilterBefore(sessionFilter, UsernamePasswordAuthenticationFilter.class);
        }

        RateLimiter rateLimiter = rateLimiterProvider.getIfAvailable();
        if (rateLimiter != null) {
            http.addFilterAfter(
                    new GeneralApiRateLimitFilter(rateLimiter, objectMapper),
                    UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }

    private static CorsConfigurationSource corsConfigurationSource(String appBaseUrl) {
        CorsConfiguration config = new CorsConfiguration();
        if (appBaseUrl != null && !appBaseUrl.isBlank() && !appBaseUrl.startsWith("${")) {
            config.setAllowedOrigins(List.of(appBaseUrl.strip()));
        } else {
            config.setAllowedOrigins(List.of());
        }
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(
                "Content-Type", "X-CSRF-Token", "X-Workspace-Id", "Idempotency-Key", "Last-Event-ID"));
        config.setExposedHeaders(List.of(SessionFilter.REQUEST_ID_HEADER, "Retry-After"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private static void writeError(
            HttpServletResponse response,
            HttpServletRequest request,
            ObjectMapper objectMapper,
            Code code,
            String message)
            throws IOException {
        String requestId = ErrorHandler.resolveRequestId(request);
        response.setStatus(code.status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiError.of(code, message, List.of(), requestId));
    }

    /** Not a Spring bean so it only runs inside the {@code @Order(2)} chain. */
    private static final class GeneralApiRateLimitFilter extends OncePerRequestFilter {

        private final RateLimiter rateLimiter;
        private final ObjectMapper objectMapper;

        private GeneralApiRateLimitFilter(RateLimiter rateLimiter, ObjectMapper objectMapper) {
            this.rateLimiter = rateLimiter;
            this.objectMapper = objectMapper;
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            String path = request.getRequestURI();
            return path.startsWith("/api/v1/health/") || path.startsWith("/internal/");
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String key = resolveClientKey(request);
            if (!rateLimiter.allow(key, RateLimiter.GENERAL_API_LIMIT_PER_MINUTE, RateLimiter.ONE_MINUTE)) {
                response.setHeader("Retry-After", "60");
                writeError(response, request, objectMapper, Code.RATE_LIMITED,
                        "Rate limit exceeded. Please try again later.");
                return;
            }
            chain.doFilter(request, response);
        }

        private static String resolveClientKey(HttpServletRequest request) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof SessionPrincipal principal) {
                return "user:" + principal.userId();
            }
            String remote = request.getRemoteAddr();
            return "ip:" + (remote == null ? "unknown" : remote);
        }
    }
}
