package guru.springframework.spring6reactive.config.health;

import guru.springframework.spring6reactive.test.config.ComposeTestSupport;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.ComposeContainer;

@SpringBootTest
@AutoConfigureWebTestClient
@Slf4j
@ActiveProfiles(value = "it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AuthServerHealthIndicatorIT {

    private static final ComposeContainer COMPOSE_CONTAINER = ComposeTestSupport
        .acquire(AuthServerHealthIndicatorIT.class);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        ComposeTestSupport.registerProperties(registry);
    }

    @AfterAll
    static void releaseComposeStack() {
        ComposeTestSupport.release();
    }

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void testAuthServerHealthCheck() {
        webTestClient.get()
            .uri("/actuator/health/authServer")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo("UP");
    }

}
