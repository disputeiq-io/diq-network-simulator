package io.disputeiq.simulator.domain;

/** Measured results from a duplicate-storm delivery simulation. */
public record StormSimulationReport(
        int uniqueDisputes,
        int totalAttempts,
        int createdOrReplayedSuccesses,
        int distinctCaseIdsObserved,
        long durationMs,
        boolean executedOnVirtualThreads) {}
