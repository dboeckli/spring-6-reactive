package guru.springframework.spring6reactive.test.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.util.TestSocketUtils;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

@Slf4j
public final class ComposeTestSupport {

    public static final String AUTH_SERVER_SERVICE = "auth-server";

    public static final String BUSYBOX_SERVICE = "busybox";

    public static final int AUTH_SERVER_PORT = 9000;

    private static final String PROJECT_PREFIX = "spring-6-reactive";

    private static ComposeContainer composeContainer;

    private static int authServerHostPort;

    private static int references;

    private ComposeTestSupport() {
    }

    public static synchronized ComposeContainer acquire(Class<?> testClass) {
        if (composeContainer == null) {
            authServerHostPort = TestSocketUtils.findAvailableTcpPort();
            ComposeContainer container = new ComposeContainer(projectName(testClass), new File("compose.yaml"))
                .withEnv("AUTH_SERVER_HOST_PORT", String.valueOf(authServerHostPort))
                .waitingFor(AUTH_SERVER_SERVICE,
                        Wait.forLogMessage(".*Started Spring6AuthServerApplication.*", 1)
                            .withStartupTimeout(Duration.ofMinutes(3)))
                .withStartupTimeout(Duration.ofMinutes(3));
            composeContainer = container;
            try {
                container.start();
                waitForAuthServerReadiness();
            }
            catch (RuntimeException ex) {
                composeContainer = null;
                try {
                    container.stop();
                }
                catch (RuntimeException stopEx) {
                    log.warn("Failed to stop compose stack after startup failure", stopEx);
                }
                throw ex;
            }
            Runtime.getRuntime()
                .addShutdownHook(new Thread(ComposeTestSupport::stopForcibly, "compose-stack-shutdown"));
        }
        references++;
        return composeContainer;
    }

    public static synchronized void release() {
        if (references == 0) {
            return;
        }
        references--;
        if (references == 0) {
            stopForcibly();
        }
    }

    private static synchronized void stopForcibly() {
        if (composeContainer == null) {
            return;
        }
        ComposeContainer container = composeContainer;
        composeContainer = null;
        references = 0;
        try {
            container.stop();
        }
        catch (RuntimeException ex) {
            log.warn("Failed to stop compose stack", ex);
        }
    }

    public static String authServerUrl() {
        if (composeContainer == null) {
            throw new IllegalStateException("Compose stack is not started");
        }
        return "http://localhost:" + authServerHostPort;
    }

    public static boolean isServiceRunning(String serviceName) {
        if (composeContainer == null) {
            return false;
        }
        return composeContainer.getContainerByServiceName(serviceName).map(ContainerState::isRunning).orElse(false);
    }

    public static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", ComposeTestSupport::authServerUrl);
        registry.add("security.auth-server-health-url", ComposeTestSupport::authServerUrl);
        registry.add("security.authorization-url", () -> authServerUrl() + "/oauth2/auth");
        registry.add("security.token-url", () -> authServerUrl() + "/oauth2/token");
        registry.add("security.refresh-url", () -> authServerUrl() + "/oauth2/refresh-token");
    }

    private static String projectName(Class<?> testClass) {
        String className = testClass.getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        return PROJECT_PREFIX + "-" + className;
    }

    private static void waitForAuthServerReadiness() {
        String readinessUrl = authServerUrl() + "/actuator/health/readiness";
        log.info("Waiting for auth server readiness at {}", readinessUrl);
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        long deadline = System.nanoTime() + Duration.ofMinutes(3).toNanos();
        while (System.nanoTime() < deadline) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(readinessUrl))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body().contains("\"status\":\"UP\"")) {
                    log.info("Auth server is ready");
                    return;
                }
            }
            catch (Exception ex) {
                log.debug("Auth server readiness check failed: {}", ex.toString());
            }
            sleep(Duration.ofSeconds(1));
        }
        throw new IllegalStateException("Auth server not ready at " + readinessUrl);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for compose services", ex);
        }
    }

}
