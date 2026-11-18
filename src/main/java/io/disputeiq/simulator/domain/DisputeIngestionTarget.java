package io.disputeiq.simulator.domain;

/** Port representing the DisputeIQ ingestion edge under duplicate network delivery. */
public interface DisputeIngestionTarget {

    String submitIdempotentDispute(String idempotencyKey, String externalRef, long amountCents);
}
