package io.disputeiq.simulator.application;

import io.disputeiq.simulator.domain.DisputeIngestionTarget;
import io.disputeiq.simulator.domain.StormSimulationReport;
import io.disputeiq.simulator.domain.StormSimulationRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fires concurrent retries across Java 21 virtual threads to verify layered idempotency. */
public class DuplicateStormUseCase {

    private static final int MAX_CONCURRENT_REQUESTS = 32;

    private final DisputeIngestionTarget ingestionTarget;
    private final Clock clock;

    public DuplicateStormUseCase(DisputeIngestionTarget ingestionTarget, Clock clock) {
        this.ingestionTarget =
                Objects.requireNonNull(ingestionTarget, "ingestionTarget must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public StormSimulationReport runStorm(StormSimulationRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        Instant started = clock.instant();
        int totalAttempts = request.uniqueDisputes() * request.retriesPerDispute();
        String batchId = UUID.randomUUID().toString().substring(0, 8);

        Set<String> distinctCaseIds = ConcurrentHashMap.newKeySet();
        AtomicBoolean sawVirtualThread = new AtomicBoolean(false);
        Semaphore bulkhead = new Semaphore(MAX_CONCURRENT_REQUESTS);
        List<Future<String>> futures = new ArrayList<>(totalAttempts);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int disputeIx = 0; disputeIx < request.uniqueDisputes(); disputeIx++) {
                String key = "storm-" + batchId + "-" + disputeIx;
                String extRef = "NET-STORM-" + batchId + "-" + disputeIx;
                long amountCents = 10_000L + disputeIx;
                for (int attempt = 0; attempt < request.retriesPerDispute(); attempt++) {
                    futures.add(
                            executor.submit(
                                    () -> {
                                        if (Thread.currentThread().isVirtual()) {
                                            sawVirtualThread.set(true);
                                        }
                                        bulkhead.acquire();
                                        try {
                                            return ingestionTarget.submitIdempotentDispute(
                                                    key, extRef, amountCents);
                                        } finally {
                                            bulkhead.release();
                                        }
                                    }));
                }
            }
        }

        int successes = 0;
        for (Future<String> future : futures) {
            try {
                String caseId = future.get();
                if (caseId != null && !caseId.isBlank()) {
                    distinctCaseIds.add(caseId);
                    successes++;
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Duplicate storm interrupted", ex);
            } catch (ExecutionException ex) {
                throw new IllegalStateException("Duplicate storm attempt failed", ex.getCause());
            }
        }

        long durationMs = Math.max(0L, Duration.between(started, clock.instant()).toMillis());
        return new StormSimulationReport(
                request.uniqueDisputes(),
                totalAttempts,
                successes,
                distinctCaseIds.size(),
                durationMs,
                sawVirtualThread.get());
    }
}
