package ai.synforge;

import java.time.ZoneOffset;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Single Spring Boot entry point for SynForge AI.
 * Run with profile {@code api} (HTTP + SSE) or {@code worker} (background jobs, no HTTP listener).
 */
@SpringBootApplication
public class SynForgeApplication {

    public static void main(String[] args) {
        // Force UTC before JDBC connects: satisfies AGENTS.md rule 13 and avoids legacy
        // Windows/JVM aliases (e.g. "Asia/Calcutta") rejected by PostgreSQL 17.
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC));
        SpringApplication.run(SynForgeApplication.class, args);
    }
}
