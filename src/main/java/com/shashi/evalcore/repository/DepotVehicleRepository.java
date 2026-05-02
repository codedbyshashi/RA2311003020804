package com.shashi.evalcore.repository;

import com.shashi.evalcore.service.dto.DepotDto;
import com.shashi.evalcore.service.dto.VehicleTaskDto;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DepotVehicleRepository — mock data store for depot and vehicle information.
 *
 * In production this would call the evaluation platform's Depots and Vehicles APIs.
 * The mock lets us demonstrate the full scheduling flow without network dependency.
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Repository
public class DepotVehicleRepository {

    /**
     * Returns a mock depot by ID, or empty if unknown.
     * A depot has a capacity expressed in total MechanicHours available.
     */
    public Optional<DepotDto> findDepotById(String depotId) {
        Map<String, DepotDto> depots = Map.of(
            "D01", new DepotDto("D01", "Northern Hub",  12),
            "D02", new DepotDto("D02", "Southern Base", 18),
            "D03", new DepotDto("D03", "Eastern Yard",   8)
        );
        return Optional.ofNullable(depots.get(depotId));
    }

    /**
     * Returns the list of vehicle maintenance tasks available at a given depot.
     * Each task has a mechanicHoursCost (weight) and an impact score (value).
     */
    public List<VehicleTaskDto> findVehicleTasksByDepotId(String depotId) {
        Map<String, List<VehicleTaskDto>> tasksByDepot = Map.of(
            "D01", List.of(
                new VehicleTaskDto("V-101", "Bus 101 — Full Service",     4, 9),
                new VehicleTaskDto("V-102", "Truck 102 — Oil Change",     2, 5),
                new VehicleTaskDto("V-103", "Van 103 — Tyre Rotation",    3, 7),
                new VehicleTaskDto("V-104", "Bus 104 — Brake Overhaul",   6, 12),
                new VehicleTaskDto("V-105", "Truck 105 — Engine Flush",   5, 10)
            ),
            "D02", List.of(
                new VehicleTaskDto("V-201", "Fleet 201 — AC Recharge",    3, 6),
                new VehicleTaskDto("V-202", "Fleet 202 — Suspension Fix", 7, 15),
                new VehicleTaskDto("V-203", "Fleet 203 — Battery Replace",2, 4),
                new VehicleTaskDto("V-204", "Fleet 204 — Full Service",   8, 18),
                new VehicleTaskDto("V-205", "Fleet 205 — Wiper Replace",  1, 2),
                new VehicleTaskDto("V-206", "Fleet 206 — Clutch Repair",  9, 20)
            ),
            "D03", List.of(
                new VehicleTaskDto("V-301", "Mini 301 — Full Service",    3, 8),
                new VehicleTaskDto("V-302", "Mini 302 — Tyre Change",     2, 4),
                new VehicleTaskDto("V-303", "Mini 303 — Coolant Top-Up",  1, 3)
            )
        );
        return tasksByDepot.getOrDefault(depotId, List.of());
    }
}
