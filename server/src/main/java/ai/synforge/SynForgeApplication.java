package ai.synforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Single Spring Boot entry point for SynForge AI.
 * Run with profile {@code api} (HTTP + SSE) or {@code worker} (background jobs, no HTTP listener).
 */
@SpringBootApplication
public class SynForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(SynForgeApplication.class, args);
    }
}
