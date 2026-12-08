package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.service.MonthlyCardService;
import com.studyroom.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/monthly-card")
public class MonthlyCardController {
    private final SessionAuth auth;
    private final MonthlyCardService cards;

    public MonthlyCardController(SessionAuth auth, MonthlyCardService cards) {
        this.auth = auth;
        this.cards = cards;
    }

    @GetMapping
    public ApiResult<BigDecimal> price(HttpServletRequest request) {
        requireMember(request);
        return ApiResult.ok(cards.price());
    }

    @PostMapping
    public ApiResult<UserService.User> buy(HttpServletRequest request) {
        return ApiResult.ok(cards.buy(requireMember(request).id()));
    }

    private UserService.User requireMember(HttpServletRequest request) {
        UserService.User user = auth.requireUser(request);
        if (!"MEMBER".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅自习人员可购买月卡");
        }
        return user;
    }
}
