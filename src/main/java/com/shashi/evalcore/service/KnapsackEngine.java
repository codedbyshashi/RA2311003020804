package com.shashi.evalcore.service;

import com.shashi.evalcore.service.dto.VehicleTaskDto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * KnapsackEngine — pure 0/1 Knapsack DP implementation.
 *
 * Problem mapping:
 *   Capacity  → total MechanicHours available at the depot
 *   Weight    → mechanicHoursCost of each vehicle task
 *   Value     → impactScore of each vehicle task
 *
 * The algorithm runs in O(n × W) time and O(n × W) space, which is perfectly
 * acceptable for the depot sizes we are dealing with (n < 50, W < 100).
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Component
public class KnapsackEngine {

    /**
     * Selects the subset of vehicle tasks that maximises total impact
     * without exceeding the available mechanic hours.
     *
     * @param tasks            All candidate tasks for this depot
     * @param mechanicCapacity Total mechanic-hours available at the depot
     * @return Selected tasks in the optimal subset
     */
    public List<VehicleTaskDto> selectOptimalTasks(List<VehicleTaskDto> tasks, int mechanicCapacity) {
        int taskCount = tasks.size();

        // dp[i][w] = max impact using first i items with capacity w
        int[][] dp = new int[taskCount + 1][mechanicCapacity + 1];

        for (int i = 1; i <= taskCount; i++) {
            VehicleTaskDto currentTask = tasks.get(i - 1);
            int taskCost   = currentTask.getMechanicHoursCost();
            int taskImpact = currentTask.getImpactScore();

            for (int remainingCapacity = 0; remainingCapacity <= mechanicCapacity; remainingCapacity++) {
                // Option A: skip this task
                dp[i][remainingCapacity] = dp[i - 1][remainingCapacity];

                // Option B: include this task if it fits and improves impact
                if (taskCost <= remainingCapacity) {
                    int impactIfIncluded = dp[i - 1][remainingCapacity - taskCost] + taskImpact;
                    if (impactIfIncluded > dp[i][remainingCapacity]) {
                        dp[i][remainingCapacity] = impactIfIncluded;
                    }
                }
            }
        }

        // Back-track through the DP table to reconstruct selected tasks
        return backtrackSelectedTasks(tasks, dp, taskCount, mechanicCapacity);
    }

    /**
     * Returns the maximum achievable impact score for the given tasks and capacity.
     * Useful for unit tests and validation without needing the full task list.
     */
    public int computeMaxImpact(List<VehicleTaskDto> tasks, int mechanicCapacity) {
        int taskCount = tasks.size();
        int[] prev = new int[mechanicCapacity + 1];

        for (int i = 0; i < taskCount; i++) {
            int taskCost   = tasks.get(i).getMechanicHoursCost();
            int taskImpact = tasks.get(i).getImpactScore();
            int[] curr = new int[mechanicCapacity + 1];

            for (int w = 0; w <= mechanicCapacity; w++) {
                curr[w] = prev[w];
                if (taskCost <= w && prev[w - taskCost] + taskImpact > curr[w]) {
                    curr[w] = prev[w - taskCost] + taskImpact;
                }
            }
            prev = curr;
        }
        return prev[mechanicCapacity];
    }

    // ── private helpers ────────────────────────────────────────────────────────

    private List<VehicleTaskDto> backtrackSelectedTasks(
            List<VehicleTaskDto> tasks,
            int[][] dp,
            int taskCount,
            int mechanicCapacity) {

        List<VehicleTaskDto> selected = new ArrayList<>();
        int remainingCapacity = mechanicCapacity;

        for (int i = taskCount; i >= 1; i--) {
            // If including item i improved the solution, it was selected
            if (dp[i][remainingCapacity] != dp[i - 1][remainingCapacity]) {
                VehicleTaskDto chosenTask = tasks.get(i - 1);
                selected.add(0, chosenTask);                          // prepend to preserve order
                remainingCapacity -= chosenTask.getMechanicHoursCost();
            }
        }

        return selected;
    }
}
