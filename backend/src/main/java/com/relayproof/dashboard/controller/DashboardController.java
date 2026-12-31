package com.relayproof.dashboard.controller;

import com.relayproof.dashboard.dto.DashboardResponse;
import com.relayproof.dashboard.service.DashboardService;
import com.relayproof.handoff.dto.HandoffResponse;
import com.relayproof.identity.security.CustomUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public DashboardResponse getDashboard(Authentication authentication) {
        return dashboardService.getDashboard(principal(authentication));
    }

    @GetMapping("/pending-handoffs")
    public List<HandoffResponse> pendingHandoffs(Authentication authentication) {
        return dashboardService.getPendingHandoffs(principal(authentication));
    }

    private CustomUserPrincipal principal(Authentication authentication) {
        return (CustomUserPrincipal) authentication.getPrincipal();
    }
}
