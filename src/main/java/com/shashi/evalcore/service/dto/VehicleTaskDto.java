package com.shashi.evalcore.service.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Data Transfer Object representing a single vehicle maintenance task.
 * Weight = mechanicHoursCost, Value = impactScore (used in knapsack DP).
 */
@Getter
@AllArgsConstructor
public class VehicleTaskDto {

    @JsonProperty("vehicleId")
    private final String vehicleId;

    @JsonProperty("description")
    private final String description;

    @JsonProperty("mechanicHoursCost")
    private final int mechanicHoursCost;

    @JsonProperty("impactScore")
    private final int impactScore;
}
