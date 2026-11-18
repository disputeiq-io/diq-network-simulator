package io.disputeiq.simulator.infrastructure;

import io.disputeiq.simulator.application.DuplicateStormUseCase;
import io.disputeiq.simulator.domain.DisputeIngestionTarget;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Infrastructure wiring for network simulator use cases. */
@Configuration
public class SimulatorConfig {

    @Bean
    public DuplicateStormUseCase duplicateStormUseCase(
            DisputeIngestionTarget ingestionTarget, Clock clock) {
        return new DuplicateStormUseCase(ingestionTarget, clock);
    }
}
