package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.service.ComplaintService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 投诉：提交（自习人员）、处理（店长）。 */
@RestController
@RequestMapping("/api")
public class ComplaintController {

    public record CreateRequest(String content) {
    }

    public record HandleRequest(String result) {
    }

    private final ComplaintService complaints;
    private final SessionAuth auth;

    public ComplaintController(ComplaintService complaints, SessionAuth auth) {
        this.complaints = complaints;
        this.auth = auth;
    }

    @GetMapping("/complaints")
    public ApiResult<List<ComplaintService.Complaint>> list(@RequestParam(required = false) String status, HttpServletRequest request) {
        var user = auth.requireUser(request);
        var list = complaints.list(status);
        return ApiResult.ok("MANAGER".equals(user.role()) ? list
                : list.stream().filter(complaint -> complaint.userId() == user.id()).toList());
    }

    @PostMapping("/complaints")
    public ApiResult<ComplaintService.Complaint> create(@RequestBody CreateRequest request, HttpServletRequest servletRequest) {
        return ApiResult.ok(complaints.create(auth.requireUser(servletRequest).id(), request.content()));
    }

    @PostMapping("/complaints/{id}/handle")
    public ApiResult<ComplaintService.Complaint> handle(@PathVariable long id, @RequestBody HandleRequest request, HttpServletRequest servletRequest) {
        return ApiResult.ok(complaints.handle(id, auth.requireManager(servletRequest).id(), request.result()));
    }
}
