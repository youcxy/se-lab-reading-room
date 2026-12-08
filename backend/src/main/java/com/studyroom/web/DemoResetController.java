package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.service.DemoResetService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/demo/reset")
public class DemoResetController {
    private final DemoResetService demo;
    private final SessionAuth auth;
    private final boolean enabled;

    public DemoResetController(DemoResetService demo, SessionAuth auth,
                               @Value("${STUDY_DEMO_RESET_ENABLED:false}") boolean enabled) {
        this.demo = demo;
        this.auth = auth;
        this.enabled = enabled;
    }

    @GetMapping
    public ApiResult<Boolean> enabled(HttpServletRequest request) {
        auth.requireManager(request);
        return ApiResult.ok(enabled);
    }

    @PostMapping
    public ApiResult<Void> reset(HttpServletRequest request) {
        auth.requireManager(request);
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "此环境未启用演示数据恢复");
        }
        demo.reset();
        return ApiResult.ok();
    }
}
