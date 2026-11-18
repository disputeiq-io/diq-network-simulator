package io.disputeiq.simulator.domain;

/** Parameters for running an idempotent duplicate-storm simulation. */
public record StormSimulationRequest(int uniqueDisputes, int retriesPerDispute) {

    public StormSimulationRequest {
        if (uniqueDisputes <= 0) {
            throw new IllegalArgumentException("uniqueDisputes must be positive");
        }
        if (retriesPerDispute <= 0) {
            throw new IllegalArgumentException("retriesPerDispute must be positive");
        }
    }
}
