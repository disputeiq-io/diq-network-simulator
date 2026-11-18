package io.disputeiq.simulator.api;

import io.disputeiq.simulator.application.DuplicateStormUseCase;
import io.disputeiq.simulator.domain.StormSimulationReport;
import io.disputeiq.simulator.domain.StormSimulationRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes duplicate-delivery storm simulation endpoints for Phase 2 resilience verification. */
@RestController
@RequestMapping("/api/v1/simulator")
public class SimulatorController {

    private final DuplicateStormUseCase stormUseCase;

    public SimulatorController(DuplicateStormUseCase stormUseCase) {
        this.stormUseCase = stormUseCase;
    }

    @PostMapping("/duplicate-storm")
    public StormSimulationReport triggerDuplicateStorm(
            @RequestBody(required = false) StormSimulationRequest request) {
        StormSimulationRequest effective =
                request != null ? request : new StormSimulationRequest(100, 10);
        return stormUseCase.runStorm(effective);
    }
}
