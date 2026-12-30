package ai.synforge.agentclient;

import java.util.regex.Pattern;

/** Removes secrets from agent text before it is stored or shown (Reference sections 9.3 and 18.3). */
final class Redactor {

    private static final Pattern SECRETS = Pattern.compile(
            "-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?(?:-----END [A-Z ]*PRIVATE KEY-----|\\z)"
                    + "|\\bsk-[A-Za-z0-9_-]{8,}"
                    + "|\\bAIza[A-Za-z0-9_-]{10,}"
                    + "|\\bgh[a-z]_[A-Za-z0-9]{10,}|\\bgithub_pat_[A-Za-z0-9_]{10,}"
                    + "|\\bAKIA[A-Z0-9]{12,}"
                    + "|(?<=\\bBearer )[A-Za-z0-9._~+/=-]{8,}",
            Pattern.CASE_INSENSITIVE);

    private Redactor() {
    }

    static String redact(String text) {
        return SECRETS.matcher(text).replaceAll("[redacted]");
    }
}
