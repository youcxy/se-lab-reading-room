package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.service.DashboardService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 店长看板。 */
@RestController
@RequestMapping("/api")
public class DashboardController {

    private final DashboardService dashboard;
    private final SessionAuth auth;

    public DashboardController(DashboardService dashboard, SessionAuth auth) {
        this.dashboard = dashboard;
        this.auth = auth;
    }

    @GetMapping("/dashboard")
    public ApiResult<DashboardService.Summary> summary(@RequestParam(required = false) String from,
                                                      @RequestParam(required = false) String to, HttpServletRequest request) {
        auth.requireManager(request);
        return ApiResult.ok(dashboard.summary(from, to));
    }

    @GetMapping("/dashboard/orders")
    public ApiResult<List<Map<String, Object>>> orders(@RequestParam(required = false) String from,
                                                       @RequestParam(required = false) String to, HttpServletRequest request) {
        auth.requireManager(request);
        return ApiResult.ok(dashboard.orders(from, to));
    }
}
