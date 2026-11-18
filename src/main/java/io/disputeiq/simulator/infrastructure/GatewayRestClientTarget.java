package io.disputeiq.simulator.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.disputeiq.platform.web.CorrelationHeaders;
import io.disputeiq.simulator.domain.DisputeIngestionTarget;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Blocking virtual-thread HTTP client driving duplicate disputes through {@code diq-gateway}. */
@Component
public class GatewayRestClientTarget implements DisputeIngestionTarget {

    private static final int MAX_IN_FLIGHT_RETRIES = 15;
    private static final long IN_FLIGHT_BACKOFF_MS = 40L;

    private final RestClient restClient;
    private final String bearerToken;
    private final ObjectMapper objectMapper;

    public GatewayRestClientTarget(
            SimulatorProperties properties, RestClient.Builder builder, ObjectMapper objectMapper) {
        this.restClient = builder.baseUrl(properties.gatewayUrl()).build();
        this.bearerToken = properties.bearerToken();
        this.objectMapper = objectMapper;
    }

    @Override
    public String submitIdempotentDispute(
            String idempotencyKey, String externalRef, long amountCents) {
        Map<String, Object> payload =
                Map.of(
                        "externalReference", externalRef,
                        "cardNetwork", "CARDNET_SYNTH",
                        "reasonCode", "10.4-CARD-ABSENT-FRAUD",
                        "amountCents", amountCents,
                        "currency", "USD",
                        "merchantName", "Simulated Network Merchant",
                        "cardholderClaim", "Automated duplicate-delivery storm test");

        for (int attempt = 0; attempt < MAX_IN_FLIGHT_RETRIES; attempt++) {
            AttemptOutcome outcome =
                    restClient
                            .post()
                            .uri("/api/v1/disputes")
                            .contentType(MediaType.APPLICATION_JSON)
                            .headers(
                                    headers -> {
                                        headers.setBearerAuth(bearerToken);
                                        headers.set(
                                                CorrelationHeaders.IDEMPOTENCY_KEY, idempotencyKey);
                                    })
                            .body(payload)
                            .exchange((req, res) -> parseAttempt(res));
            if (!outcome.inFlight()) {
                return outcome.caseId();
            }
            sleepBackoff();
        }
        throw new IllegalStateException(
                "Exhausted in-flight 409 retries for Idempotency-Key " + idempotencyKey);
    }

    private AttemptOutcome parseAttempt(
            RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse res) throws IOException {
        int status = res.getStatusCode().value();
        String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
        if (status == 409) {
            return new AttemptOutcome(true, null);
        }
        if (status >= 400) {
            throw new IllegalStateException("Gateway returned HTTP " + status + ": " + raw);
        }
        JsonNode node = objectMapper.readTree(raw);
        return new AttemptOutcome(false, node.path("id").asText());
    }

    private static void sleepBackoff() {
        try {
            Thread.sleep(IN_FLIGHT_BACKOFF_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for in-flight lease", ex);
        }
    }

    private record AttemptOutcome(boolean inFlight, String caseId) {}
}
