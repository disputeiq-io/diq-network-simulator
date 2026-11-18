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

        return restClient
                .post()
                .uri("/api/v1/disputes")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(
                        headers -> {
                            headers.setBearerAuth(bearerToken);
                            headers.set(CorrelationHeaders.IDEMPOTENCY_KEY, idempotencyKey);
                        })
                .body(payload)
                .exchange((req, res) -> parseCaseId(res));
    }

    private String parseCaseId(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse res)
            throws IOException {
        String raw = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
        if (res.getStatusCode().value() >= 400) {
            throw new IllegalStateException(
                    "Gateway returned HTTP " + res.getStatusCode().value() + ": " + raw);
        }
        JsonNode node = objectMapper.readTree(raw);
        return node.path("id").asText();
    }
}
