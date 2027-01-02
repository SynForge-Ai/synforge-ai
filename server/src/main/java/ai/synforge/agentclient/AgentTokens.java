package ai.synforge.agentclient;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.f4b6a3.uuid.UuidCreator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Issues and checks the bearer tokens between Java and the agent service. A token is {@code claims.sealed.mac}:
 *
 * <ul>
 *   <li>{@code claims}: kind, token ID, run ID and expiry. Python reads these.
 *   <li>{@code sealed}: workspace, job and fence, encrypted with a key that only Java has and bound to the claims.
 *   <li>{@code mac}: made with the key shared with Python, so Python can check who sent the token.
 * </ul>
 *
 * Python therefore cannot create a token that Java accepts. {@code agents/app/tokens.py} is the other side.
 */
@Component
public class AgentTokens {

    private static final int MIN_SECRET_LENGTH = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String LOCAL_SECRET = "change-me";
    private static final ObjectMapper JSON = new ObjectMapper();

    private record Claims(String kind, UUID id, @JsonInclude(JsonInclude.Include.NON_NULL) UUID run, long exp) {
    }

    private record Sealed(
            UUID workspace, @JsonInclude(JsonInclude.Include.NON_NULL) UUID job,
            @JsonInclude(JsonInclude.Include.NON_NULL) Long fence) {
    }

    private final SecretKeySpec sealingKey;
    private final SecretKeySpec sharedKey;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    AgentTokens(
            @Value("${AGENT_TOKEN_SECRET:}") String tokenSecret,
            @Value("${AGENT_SHARED_SECRET:}") String sharedSecret,
            Environment environment) {
        this(tokenSecret, sharedSecret, environment.acceptsProfiles(Profiles.of("local", "ci")), Clock.systemUTC());
    }

    AgentTokens(String tokenSecret, String sharedSecret, boolean local, Clock clock) {
        this.sealingKey = new SecretKeySpec(
                sha256(secret("AGENT_TOKEN_SECRET", tokenSecret, local)), "AES");
        this.sharedKey = new SecretKeySpec(
                secret("AGENT_SHARED_SECRET", sharedSecret, local).getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        if (!local && tokenSecret.equals(sharedSecret)) {
            throw new IllegalStateException("AGENT_TOKEN_SECRET and AGENT_SHARED_SECRET must differ");
        }
        this.clock = clock;
    }

    /** @param jobId and fence of the claim that starts or resumes the run */
    public String issueRun(UUID workspaceId, UUID runId, UUID jobId, long fence, Duration validFor) {
        return issue("run", runId, new Sealed(workspaceId, jobId, fence), validFor);
    }

    public String issueService(UUID workspaceId, AgentToken.Purpose purpose, Duration validFor) {
        return issue(purpose.name().toLowerCase(Locale.ROOT), null, new Sealed(workspaceId, null, null), validFor);
    }

    /** Empty if the token is malformed, changed, expired or not from this platform. */
    public Optional<AgentToken> verify(String token) {
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            byte[] mac = Base64.getUrlDecoder().decode(parts[2]);
            if (!MessageDigest.isEqual(mac(parts[0] + "." + parts[1]), mac)) {
                return Optional.empty();
            }
            Sealed sealed = JSON.readValue(open(parts[1], parts[0]), Sealed.class);
            Claims claims = JSON.readValue(Base64.getUrlDecoder().decode(parts[0]), Claims.class);
            if (claims.exp() <= clock.instant().getEpochSecond()) {
                return Optional.empty();
            }
            if (claims.kind().equals("run")) {
                return Optional.of(new AgentToken.Run(
                        claims.id(), sealed.workspace(), claims.run(), sealed.job(), sealed.fence()));
            }
            return Optional.of(new AgentToken.Service(
                    claims.id(), sealed.workspace(),
                    AgentToken.Purpose.valueOf(claims.kind().toUpperCase(Locale.ROOT))));
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private String issue(String kind, UUID runId, Sealed content, Duration validFor) {
        if (validFor.toSeconds() < 1) {
            throw new IllegalArgumentException("validFor must be at least one second");
        }
        try {
            long expiry = clock.instant().plus(validFor).getEpochSecond();
            String claims = encode(JSON.writeValueAsBytes(
                    new Claims(kind, UuidCreator.getTimeOrderedEpoch(), runId, expiry)));
            String signed = claims + "." + seal(JSON.writeValueAsBytes(content), claims);
            return signed + "." + encode(mac(signed));
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Could not issue a token", e);
        }
    }

    private String seal(byte[] content, String claims) throws GeneralSecurityException {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce, claims).doFinal(content);
        byte[] sealed = Arrays.copyOf(nonce, NONCE_BYTES + encrypted.length);
        System.arraycopy(encrypted, 0, sealed, NONCE_BYTES, encrypted.length);
        return encode(sealed);
    }

    private byte[] open(String sealed, String claims) throws GeneralSecurityException {
        byte[] bytes = Base64.getUrlDecoder().decode(sealed);
        byte[] nonce = Arrays.copyOf(bytes, NONCE_BYTES);
        return cipher(Cipher.DECRYPT_MODE, nonce, claims).doFinal(bytes, NONCE_BYTES, bytes.length - NONCE_BYTES);
    }

    private Cipher cipher(int mode, byte[] nonce, String claims) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, sealingKey, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(claims.getBytes(StandardCharsets.US_ASCII));
        return cipher;
    }

    private byte[] mac(String signed) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(sharedKey);
        return mac.doFinal(signed.getBytes(StandardCharsets.US_ASCII));
    }

    private static String secret(String name, String value, boolean local) {
        if (local) {
            return value.isBlank() ? LOCAL_SECRET : value;
        }
        if (value.strip().length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(name + " must have at least " + MIN_SECRET_LENGTH + " characters");
        }
        return value;
    }

    private static byte[] sha256(String value) {
        return Hashes.sha256(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
