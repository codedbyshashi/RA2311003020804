package com.shashi.evalcore.service;

import com.shashi.evalcore.domain.SchedulerResult;
import com.shashi.evalcore.exception.EvalCoreException;
import com.shashi.evalcore.middleware.TraceLogger;
import com.shashi.evalcore.repository.DepotVehicleRepository;
import com.shashi.evalcore.service.dto.DepotDto;
import com.shashi.evalcore.service.dto.VehicleTaskDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * VehicleSchedulerService — orchestrates data retrieval, DP optimisation,
 * and result assembly for the vehicle scheduling use-case.
 *
 * Logging is emitted at every meaningful stage so the TraceLogger gets
 * exercised across multiple package categories (service, repository, db).
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Service
public class VehicleSchedulerService {

    private final DepotVehicleRepository depotRepo;
    private final KnapsackEngine knapsackEngine;
    private final TraceLogger tracer;

    @Autowired
    public VehicleSchedulerService(DepotVehicleRepository depotRepo,
                                   KnapsackEngine knapsackEngine,
                                   TraceLogger tracer) {
        this.depotRepo     = depotRepo;
        this.knapsackEngine = knapsackEngine;
        this.tracer        = tracer;
    }

    /**
     * Orchestrates the full scheduling flow for a given depot:
     * fetch depot → fetch vehicles → run knapsack → return result.
     *
     * @param depotId Identifier of the target depot
     * @return SchedulerResult with selected vehicles and metrics
     * @throws EvalCoreException with 404 if the depot does not exist
     */
    public SchedulerResult scheduleForDepot(String depotId) {
        tracer.log("backend", "info", "service",
            "Starting vehicle scheduling for depotId=" + depotId);

        // ── Step 1: Fetch depot metadata ──────────────────────────────────────
        tracer.log("backend", "debug", "repository",
            "Querying depot record for depotId=" + depotId);

        DepotDto depot = depotRepo.findDepotById(depotId)
            .orElseThrow(() -> {
                tracer.log("backend", "warn", "service",
                    "No depot found for depotId=" + depotId);
                return new EvalCoreException(
                    "Depot not found: " + depotId, 404
                );
            });

        tracer.log("backend", "info", "db",
            "Depot loaded: name=" + depot.getName()
            + " capacity=" + depot.getMechanicHoursCapacity() + "h");

        // ── Step 2: Load vehicle tasks ─────────────────────────────────────────
        tracer.log("backend", "debug", "repository",
            "Fetching vehicle tasks for depotId=" + depotId);

        List<VehicleTaskDto> candidateTasks = depotRepo.findVehicleTasksByDepotId(depotId);

        tracer.log("backend", "info", "service",
            "Loaded " + candidateTasks.size() + " candidate tasks for depot=" + depot.getName());

        if (candidateTasks.isEmpty()) {
            tracer.log("backend", "warn", "service",
                "No vehicle tasks available for depotId=" + depotId + "; returning empty schedule");
            return SchedulerResult.builder()
                .depotId(depotId)
                .selectedVehicles(List.of())
                .totalMechanicHoursUsed(0)
                .totalImpact(0)
                .capacityLimit(depot.getMechanicHoursCapacity())
                .build();
        }

        // ── Step 3: Run 0/1 Knapsack DP ───────────────────────────────────────
        tracer.log("backend", "info", "service",
            "Running 0/1 Knapsack DP — tasks=" + candidateTasks.size()
            + " capacity=" + depot.getMechanicHoursCapacity() + "h");

        List<VehicleTaskDto> optimisedSelection =
            knapsackEngine.selectOptimalTasks(candidateTasks, depot.getMechanicHoursCapacity());

        // ── Step 4: Aggregate metrics ──────────────────────────────────────────
        int totalHoursUsed = optimisedSelection.stream()
            .mapToInt(VehicleTaskDto::getMechanicHoursCost)
            .sum();

        int totalImpact = optimisedSelection.stream()
            .mapToInt(VehicleTaskDto::getImpactScore)
            .sum();

        List<String> vehicleIds = optimisedSelection.stream()
            .map(VehicleTaskDto::getVehicleId)
            .toList();

        tracer.log("backend", "info", "service",
            "Scheduling complete for depotId=" + depotId
            + " | selected=" + vehicleIds.size()
            + " tasks | hoursUsed=" + totalHoursUsed
            + "/" + depot.getMechanicHoursCapacity()
            + " | totalImpact=" + totalImpact);

        return SchedulerResult.builder()
            .depotId(depotId)
            .selectedVehicles(vehicleIds)
            .totalMechanicHoursUsed(totalHoursUsed)
            .totalImpact(totalImpact)
            .capacityLimit(depot.getMechanicHoursCapacity())
            .build();
    }
}
