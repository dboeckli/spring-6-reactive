package guru.springframework.spring6reactive;

import guru.springframework.spring6reactive.controller.BeerController;
import guru.springframework.spring6reactive.test.config.ComposeTestSupport;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.testcontainers.containers.ComposeContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureWebTestClient
@ActiveProfiles(value = "test")
@Slf4j
class Spring6ReactiveApplicationComposeIT {

    private static final ComposeContainer COMPOSE_CONTAINER = ComposeTestSupport
        .acquire(Spring6ReactiveApplicationComposeIT.class);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url",
                () -> "r2dbc:h2:mem:///composetestdb?options=DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=TRUE");
        ComposeTestSupport.registerProperties(registry);
    }

    @AfterAll
    static void releaseComposeStack() {
        ComposeTestSupport.release();
    }

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    ObjectMapper objectMapper;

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

    @Test
    void testReadiness() {
        webTestClient.get()
            .uri("/actuator/health/readiness")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo("UP");
    }

    @Test
    void testListBeersWithAuthToken() {
        String accessToken = fetchAccessToken();

        webTestClient.get()
            .uri(BeerController.BEER_PATH)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.size()")
            .value(size -> assertEquals(3, size));
    }

    @Test
    void testBusyboxServiceIsRunning() {
        assertTrue(ComposeTestSupport.isServiceRunning(ComposeTestSupport.BUSYBOX_SERVICE));
    }

    private String fetchAccessToken() {
        WebTestClient authClient = WebTestClient.bindToServer().baseUrl(ComposeTestSupport.authServerUrl()).build();
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("scope", "message.read message.write");

        byte[] tokenBody = authClient.post()
            .uri("/oauth2/token")
            .headers(headers -> headers.setBasicAuth("messaging-client", "secret"))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .bodyValue(form)
            .exchange()
            .expectStatus()
            .is2xxSuccessful()
            .expectBody()
            .returnResult()
            .getResponseBodyContent();
        assertNotNull(tokenBody, "Token response body should not be null");

        JsonNode json = objectMapper.readTree(tokenBody);
        JsonNode token = json.get("access_token");
        assertNotNull(token, "Token response should contain access_token");
        assertFalse(token.asString().isBlank(), "access_token should not be blank");
        return token.asString();
    }

}
