package ai.synforge.agentclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AgentTokensTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");
    private static final String SECRET = "a".repeat(32);
    private static final String SHARED = "b".repeat(32);
    private static final Duration HOUR = Duration.ofHours(1);

    private final AgentTokens tokens = tokens(SECRET, SHARED, NOW);
    private final UUID workspace = UUID.randomUUID();
    private final UUID run = UUID.randomUUID();
    private final UUID job = UUID.randomUUID();

    @Test
    void returnsWhatWasIssued() {
        assertThat(tokens.verify(tokens.issueRun(workspace, run, job, 7, HOUR))).get()
                .isInstanceOfSatisfying(AgentToken.Run.class, token -> {
                    assertThat(token.workspaceId()).isEqualTo(workspace);
                    assertThat(token.runId()).isEqualTo(run);
                    assertThat(token.jobId()).isEqualTo(job);
                    assertThat(token.fence()).isEqualTo(7);
                });
        for (AgentToken.Purpose purpose : AgentToken.Purpose.values()) {
            assertThat(tokens.verify(tokens.issueService(workspace, purpose, HOUR))).get()
                    .isInstanceOfSatisfying(AgentToken.Service.class, token -> {
                        assertThat(token.workspaceId()).isEqualTo(workspace);
                        assertThat(token.purpose()).isEqualTo(purpose);
                    });
        }
    }

    @Test
    void refusesExpiredTokens() {
        String token = tokens.issueRun(workspace, run, job, 1, HOUR);

        assertThat(tokens(SECRET, SHARED, NOW.plusSeconds(3599)).verify(token)).isPresent();
        assertThat(tokens(SECRET, SHARED, NOW.plusSeconds(3600)).verify(token)).isEmpty();
    }

    @Test
    void refusesEveryChangedCharacter() {
        String token = tokens.issueRun(workspace, run, job, 1, HOUR);

        for (int i = 0; i < token.length(); i++) {
            char other = token.charAt(i) == 'A' ? 'B' : 'A';
            String changed = token.substring(0, i) + other + token.substring(i + 1);
            // The last character of a part can hold unused bits, which decode to the same token.
            assertThat(tokens.verify(changed)).as("position " + i)
                    .satisfiesAnyOf(t -> assertThat(t).isEmpty(), t -> assertThat(t).isEqualTo(tokens.verify(token)));
        }
        for (String broken : new String[] {"", ".", "..", "a.b", "a.b.c", token + ".x", "é.é.é"}) {
            assertThat(tokens.verify(broken)).as(broken).isEmpty();
        }
    }

    /** Python knows the shared secret. That must not be enough to create a token. */
    @Test
    void refusesTokensMadeWithTheSharedSecretOnly() {
        String forged = tokens("c".repeat(32), SHARED, NOW).issueRun(workspace, run, job, 1, HOUR);
        assertThat(tokens.verify(forged)).isEmpty();
    }

    @Test
    void refusesASealedPartMovedToOtherClaims() throws Exception {
        String[] first = tokens.issueRun(workspace, run, job, 1, HOUR).split("\\.");
        String[] second = tokens.issueRun(UUID.randomUUID(), UUID.randomUUID(), job, 1, HOUR).split("\\.");
        String signed = first[0] + "." + second[1];
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(SHARED.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String mixed = signed + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(signed.getBytes(StandardCharsets.US_ASCII)));

        assertThat(tokens.verify(mixed)).isEmpty();
    }

    @Test
    void hidesWorkspaceJobAndFenceFromPython() {
        String[] parts = tokens.issueRun(workspace, run, job, 7, HOUR).split("\\.");
        String readable = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);

        assertThat(readable).contains(run.toString())
                .doesNotContain(workspace.toString(), job.toString(), "fence");
    }

    /** The same token is checked by {@code agents/tests/test_tokens.py}. */
    @Test
    void readsTheTokenThatBothLanguagesCheck() {
        assertThat(tokens.verify(SAMPLE)).get().isInstanceOfSatisfying(AgentToken.Run.class, token -> {
            assertThat(token.runId()).isEqualTo(UUID.fromString("0190a000-0000-7000-8000-000000000001"));
            assertThat(token.fence()).isEqualTo(3);
        });
    }

    @Test
    void needsStrongAndDifferentSecretsOutsideLocal() {
        for (String weak : new String[] {"", "change-me", "a".repeat(31), " ".repeat(40), "a" + " ".repeat(40)}) {
            assertThatIllegalStateException().isThrownBy(() -> tokens(weak, SHARED, NOW));
            assertThatIllegalStateException().isThrownBy(() -> tokens(SECRET, weak, NOW));
        }
        assertThatIllegalStateException().isThrownBy(() -> tokens(SECRET, SECRET, NOW));

        var local = new AgentTokens("", "", true, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(local.verify(local.issueRun(workspace, run, job, 1, HOUR))).isPresent();
    }

    private static AgentTokens tokens(String secret, String shared, Instant now) {
        return new AgentTokens(secret, shared, false, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static final String SAMPLE = 
            "eyJraW5kIjoicnVuIiwiaWQiOiIwMWEyYzY0YS00NTY4LTdjYTQtOGEyZi02ZjE3NDRjNzRmZjIiLCJydW4iOiIwMT"
            + "kwYTAwMC0wMDAwLTcwMDAtODAwMC0wMDAwMDAwMDAwMDEiLCJleHAiOjQ5NTIyMjQ4MDB9.D2dBz4xq6aHaZ8E_QDm"
            + "PdzawbIhBl9-NathiRVtY8-LkdDU5uPJLmq4T-WO4c3MW32wKc-oftGcFgvlk7Gsk3PZjQ71XElLkg2Ca60GbILXCN"
            + "jAhNg0CjB0Xhrie_gnwhiKT7dUGdZkTTKovHakKi8efrTRTK5cMhqk8DU8Bk-dt2VM3loXW.J-9699OzkqpxkpZqcr"
            + "zKfWXwxUmtXMi6IyJNPCxke_4";
}
