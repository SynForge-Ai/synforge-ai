package ai.synforge.security;

import ai.synforge.common.ErrorHandler;
import ai.synforge.common.Ids;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates browser requests using the {@code SYNFORGE_SESSION} cookie (hashed server-side in {@code sessions})
 * and attaches a per-request {@code X-Request-Id} for logging and §14.4 error responses.
 */
public class SessionFilter extends OncePerRequestFilter {

    public static final String SESSION_COOKIE = "SYNFORGE_SESSION";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final SessionLookup sessionLookup;

    public SessionFilter(JdbcTemplate jdbc) {
        this(tokenHash -> {
            List<SessionPrincipal> rows = jdbc.query(
                    """
                    SELECT s.id, s.user_id, u.email
                    FROM sessions s
                    JOIN users u ON u.id = s.user_id
                    WHERE s.token_hash = ?
                      AND s.revoked_at IS NULL
                      AND s.expires_at > now()
                      AND u.status = 'active'
                    """,
                    (rs, rowNum) -> new SessionPrincipal(
                            rs.getObject("id", UUID.class),
                            rs.getObject("user_id", UUID.class),
                            rs.getString("email")),
                    tokenHash);
            return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
        });
    }

    public SessionFilter(SessionLookup sessionLookup) {
        this.sessionLookup = sessionLookup;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = resolveOrCreateRequestId(request);
        request.setAttribute(ErrorHandler.REQUEST_ID_ATTR, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        MDC.put("requestId", requestId);

        try {
            extractSessionCookie(request)
                    .filter(raw -> !raw.isBlank())
                    .map(SessionFilter::hashToken)
                    .flatMap(sessionLookup::findActive)
                    .ifPresent(principal -> {
                        var context = SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
                        SecurityContextHolder.setContext(context);
                    });
            chain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
        }
    }

    public static String hashToken(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static Optional<String> extractSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (SESSION_COOKIE.equals(cookie.getName())) {
                return Optional.ofNullable(cookie.getValue());
            }
        }
        return Optional.empty();
    }

    private static String resolveOrCreateRequestId(HttpServletRequest request) {
        String incoming = request.getHeader(REQUEST_ID_HEADER);
        if (incoming != null && !incoming.isBlank() && incoming.length() <= 64 && incoming.matches("[A-Za-z0-9_-]+")) {
            return incoming;
        }
        return Ids.newId().toString();
    }

    public record SessionPrincipal(UUID sessionId, UUID userId, String email) {}

    @FunctionalInterface
    public interface SessionLookup {
        Optional<SessionPrincipal> findActive(String tokenHash);
    }
}
