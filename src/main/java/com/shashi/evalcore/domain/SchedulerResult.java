package com.shashi.evalcore.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Result of the 0/1 Knapsack vehicle scheduling algorithm.
 * Carries which vehicles were selected and the total mechanic hours consumed.
 */
@Getter
@Builder
public class SchedulerResult {

    @JsonProperty("depotId")
    private final String depotId;

    @JsonProperty("selectedVehicles")
    private final List<String> selectedVehicles;

    @JsonProperty("totalMechanicHoursUsed")
    private final int totalMechanicHoursUsed;

    @JsonProperty("totalImpact")
    private final int totalImpact;

    @JsonProperty("capacityLimit")
    private final int capacityLimit;
}
