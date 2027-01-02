package ai.synforge.agentclient;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RedactorTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "sk-abc123DEF456", "sk-ant-api03-abc_DEF-123", "AIzaSyA1234567890", "ghp_abcdefghijkl123",
        "github_pat_11ABCDEFG0123", "AKIAIOSFODNN7EXAMPLE",
        "-----BEGIN RSA PRIVATE KEY-----\nabc\n-----END RSA PRIVATE KEY-----", "-----BEGIN PRIVATE KEY-----\ncut off"
    })
    void removesSecrets(String secret) {
        assertThat(Redactor.redact("key: " + secret)).isEqualTo("key: [redacted]");
    }

    @Test
    void keepsTheRest() {
        assertThat(Redactor.redact("Authorization: Bearer abc.def-123, done"))
                .isEqualTo("Authorization: Bearer [redacted], done");
        String text = "The bearer of the task-list-item asked for sk- and a risk-based-approach";
        assertThat(Redactor.redact(text)).isEqualTo(text);
    }
}
