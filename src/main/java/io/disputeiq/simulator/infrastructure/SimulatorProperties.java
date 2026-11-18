package io.disputeiq.simulator.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Target gateway coordinates for network simulator traffic. */
@ConfigurationProperties(prefix = "diq.simulator")
public record SimulatorProperties(String gatewayUrl, String bearerToken) {

    public SimulatorProperties {
        if (gatewayUrl == null || gatewayUrl.isBlank()) {
            gatewayUrl = "http://localhost:8080";
        }
        if (bearerToken == null || bearerToken.isBlank()) {
            bearerToken = "dev-token-simulator";
        }
    }
}
