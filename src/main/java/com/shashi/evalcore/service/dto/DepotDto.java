package com.shashi.evalcore.service.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Data Transfer Object representing a maintenance depot.
 */
@Getter
@AllArgsConstructor
public class DepotDto {

    @JsonProperty("depotId")
    private final String depotId;

    @JsonProperty("name")
    private final String name;

    @JsonProperty("mechanicHoursCapacity")
    private final int mechanicHoursCapacity;
}
