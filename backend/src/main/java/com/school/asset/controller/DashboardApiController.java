// backend/src/main/java/com/school/asset/controller/DashboardApiController.java
package com.school.asset.controller;

import com.school.asset.dto.DashboardChartsDto;
import com.school.asset.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * JSON API supplying datasets for all Chart.js charts on the dashboard.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardApiController {

    private final DashboardService dashboardService;

    @GetMapping("/charts")
    public DashboardChartsDto charts() {
        return dashboardService.buildChartData();
    }
}
