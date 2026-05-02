package com.shashi.evalcore.controller;

import com.shashi.evalcore.domain.SchedulerResult;
import com.shashi.evalcore.middleware.TraceLogger;
import com.shashi.evalcore.service.VehicleSchedulerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * VehicleSchedulerController — exposes the vehicle scheduling optimisation
 * as a REST endpoint.
 *
 * Route:
 *   GET /scheduler/{depotId}
 *
 * Returns the 0/1 Knapsack-optimised list of vehicle maintenance tasks
 * that maximise impact within the depot's available mechanic hours.
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@RestController
@RequestMapping("/scheduler")
public class VehicleSchedulerController {

    private final VehicleSchedulerService schedulerService;
    private final TraceLogger tracer;

    @Autowired
    public VehicleSchedulerController(VehicleSchedulerService schedulerService,
                                      TraceLogger tracer) {
        this.schedulerService = schedulerService;
        this.tracer           = tracer;
    }

    /**
     * GET /scheduler/{depotId}
     *
     * Triggers the full scheduling pipeline for the specified depot.
     * Responds with the selected vehicle IDs, hours used, and total impact.
     *
     * @param depotId Depot identifier (e.g. D01, D02, D03)
     */
    @GetMapping("/{depotId}")
    public ResponseEntity<SchedulerResult> getOptimalSchedule(@PathVariable String depotId) {
        tracer.log("backend", "info", "controller",
            "GET /scheduler/" + depotId + " — received scheduling request");

        tracer.log("backend", "debug", "route",
            "Routing depotId=" + depotId + " to VehicleSchedulerService");

        SchedulerResult result = schedulerService.scheduleForDepot(depotId);

        tracer.log("backend", "info", "controller",
            "GET /scheduler/" + depotId + " — returning "
            + result.getSelectedVehicles().size() + " scheduled tasks"
            + " | impact=" + result.getTotalImpact()
            + " | hoursUsed=" + result.getTotalMechanicHoursUsed()
            + "/" + result.getCapacityLimit());

        return ResponseEntity.ok(result);
    }
}
