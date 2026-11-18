package io.disputeiq.simulator;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.disputeiq.platform.idempotency.IdempotencyKey;
import io.disputeiq.platform.idempotency.IdempotencyRecord;
import io.disputeiq.platform.idempotency.IdempotencyStore;
import io.disputeiq.platform.idempotency.InMemoryIdempotencyStore;
import io.disputeiq.platform.idempotency.RequestFingerprint;
import io.disputeiq.platform.tenancy.TenantId;
import io.disputeiq.platform.web.CorrelationHeaders;
import io.disputeiq.simulator.domain.StormSimulationReport;
import io.disputeiq.simulator.domain.StormSimulationRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DuplicateStormIntegrationTest {

    private static final TenantId SIMULATOR_TENANT =
            TenantId.of("11111111-1111-1111-1111-111111111111");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final IdempotencyStore GATEWAY_IDEMPOTENCY = new InMemoryIdempotencyStore();
    private static final ConcurrentHashMap<String, String> PERSISTED_CASES =
            new ConcurrentHashMap<>();

    private static HttpServer gatewayServer;

    @Autowired private TestRestTemplate restTemplate;

    @BeforeAll
    static void startIdempotentGatewayStub() throws IOException {
        gatewayServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 1024);
        gatewayServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        gatewayServer.createContext(
                "/api/v1/disputes",
                exchange -> {
                    String rawBody =
                            new String(
                                    exchange.getRequestBody().readAllBytes(),
                                    StandardCharsets.UTF_8);
                    String rawKey =
                            exchange.getRequestHeaders()
                                    .getFirst(CorrelationHeaders.IDEMPOTENCY_KEY);
                    IdempotencyKey key = IdempotencyKey.of(rawKey);
                    String fp = RequestFingerprint.sha256Hex("POST", "/api/v1/disputes", rawBody);

                    IdempotencyStore.ClaimResult claim =
                            GATEWAY_IDEMPOTENCY.tryClaim(
                                    SIMULATOR_TENANT, key, fp, Duration.ofSeconds(30));

                    String responseBody;
                    if (claim instanceof IdempotencyStore.Replay replay) {
                        responseBody = replay.record().responseBody();
                    } else if (claim instanceof IdempotencyStore.InFlight) {
                        // Simulate layer-2 service DB idempotent lookup during concurrent race.
                        JsonNode json = MAPPER.readTree(rawBody);
                        String extRef = json.path("externalReference").asText();
                        String caseId =
                                PERSISTED_CASES.computeIfAbsent(
                                        extRef, ignored -> UUID.randomUUID().toString());
                        responseBody = "{\"id\":\"" + caseId + "\",\"state\":\"FILED\"}";
                    } else {
                        JsonNode json = MAPPER.readTree(rawBody);
                        String extRef = json.path("externalReference").asText();
                        String caseId =
                                PERSISTED_CASES.computeIfAbsent(
                                        extRef, ignored -> UUID.randomUUID().toString());
                        responseBody = "{\"id\":\"" + caseId + "\",\"state\":\"FILED\"}";
                        GATEWAY_IDEMPOTENCY.complete(
                                SIMULATOR_TENANT,
                                key,
                                new IdempotencyRecord(
                                        201, "application/json", responseBody, fp, Instant.now()),
                                Duration.ofHours(24));
                    }

                    byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(201, bytes.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(bytes);
                    }
                });
        gatewayServer.start();
    }

    @AfterAll
    static void stopGatewayStub() {
        if (gatewayServer != null) {
            gatewayServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerGatewayUrl(DynamicPropertyRegistry registry) {
        registry.add(
                "diq.simulator.gateway-url",
                () -> "http://127.0.0.1:" + gatewayServer.getAddress().getPort());
    }

    @Test
    void delivers1000ConcurrentRetriesAndProducesExactly100UniqueDisputes() {
        ResponseEntity<StormSimulationReport> response =
                restTemplate.postForEntity(
                        "/api/v1/simulator/duplicate-storm",
                        new StormSimulationRequest(100, 10),
                        StormSimulationReport.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        StormSimulationReport report = response.getBody();
        assertThat(report).isNotNull();
        assertThat(report.uniqueDisputes()).isEqualTo(100);
        assertThat(report.totalAttempts()).isEqualTo(1000);
        assertThat(report.createdOrReplayedSuccesses()).isEqualTo(1000);
        assertThat(report.distinctCaseIdsObserved()).isEqualTo(100);
        assertThat(report.executedOnVirtualThreads()).isTrue();
        assertThat(PERSISTED_CASES).hasSize(100);
    }
}
