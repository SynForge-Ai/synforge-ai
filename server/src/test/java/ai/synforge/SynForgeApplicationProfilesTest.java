package ai.synforge;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

class SynForgeApplicationProfilesTest {

    @Test
    void apiProfileEnablesServletWebServerOnPort8080() throws Exception {
        ConfigurableEnvironment env = loadEnvironment("api");
        assertThat(env.getProperty("spring.main.web-application-type")).isEqualTo("servlet");
        assertThat(env.getProperty("server.port")).isEqualTo("8080");
    }

    @Test
    void workerProfileDisablesWebServer() throws Exception {
        ConfigurableEnvironment env = loadEnvironment("worker");
        assertThat(env.getProperty("spring.main.web-application-type")).isEqualTo("none");
    }

    @Test
    void localProfileSuppliesQuickStartDefaults() throws Exception {
        ConfigurableEnvironment env = loadEnvironment("local", "api");
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://localhost:5432/synforge");
        assertThat(env.getProperty("spring.data.redis.url")).isEqualTo("redis://localhost:6379");
        assertThat(env.getProperty("synforge.sandbox-runtime")).isEqualTo("runc");
    }

    private static ConfigurableEnvironment loadEnvironment(String... profiles) throws Exception {
        StandardEnvironment env = new StandardEnvironment();
        env.setActiveProfiles(profiles);
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load("application", new ClassPathResource("application.yml"));
        for (PropertySource<?> source : sources) {
            Object active = source.getProperty("spring.config.activate.on-profile");
            if (active == null || env.acceptsProfiles(org.springframework.core.env.Profiles.of(active.toString()))) {
                env.getPropertySources().addFirst(source);
            }
        }
        return env;
    }
}
