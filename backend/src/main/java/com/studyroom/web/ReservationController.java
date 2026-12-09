package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.common.BizException;
import com.studyroom.service.CloudBillingClient;
import com.studyroom.service.ReservationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.RequestHeader;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/** 预约生命周期与云端计费。 */
@RestController
@RequestMapping("/api")
public class ReservationController {

    public record QuoteRequest(BigDecimal unitPrice, int minutes) {
    }

    private final ReservationService reservations;
    private final CloudBillingClient cloud;
    private final SessionAuth auth;
    private final byte[] triggerTokenHash;

    public ReservationController(ReservationService reservations, CloudBillingClient cloud,
                                 SessionAuth auth, @Value("${STUDY_TIMEOUT_TRIGGER_TOKEN:}") String triggerToken,
                                 @Value("${STUDY_TIMEOUT_TRIGGER_TOKEN_SHA256:}") String triggerTokenHash) {
        this.reservations = reservations;
        this.cloud = cloud;
        this.auth = auth;
        this.triggerTokenHash = !triggerTokenHash.isBlank() ? HexFormat.of().parseHex(triggerTokenHash)
                : triggerToken.isBlank() ? new byte[0] : sha256(triggerToken);
    }

    @GetMapping("/reservations")
    public ApiResult<List<ReservationService.Reservation>> list(HttpServletRequest request) {
        return ApiResult.ok(reservations.listByUser(auth.requireUser(request).id()));
    }

    @GetMapping("/bills")
    public ApiResult<List<ReservationService.BillView>> bills(HttpServletRequest request) {
        return ApiResult.ok(reservations.listBills(auth.requireUser(request).id()));
    }

    @GetMapping("/reservations/{id}")
    public ApiResult<ReservationService.Reservation> one(@PathVariable long id, HttpServletRequest request) {
        long userId = auth.requireUser(request).id();
        ReservationService.Reservation reservation = reservations.require(id);
        if (reservation.userId() != userId) {
            throw new BizException("只能查看自己的预约");
        }
        return ApiResult.ok(reservation);
    }

    @PostMapping("/reservations/{id}/checkin")
    public ApiResult<ReservationService.Reservation> checkin(@PathVariable long id, HttpServletRequest request) {
        ReservationService.Reservation reservation = reservations.checkin(id, auth.requireUser(request).id());
        if ("EXPIRED".equals(reservation.status())) {
            throw new BizException("已超过签到时限，座位已释放，本单按超时处理");
        }
        return ApiResult.ok(reservation);
    }

    @PostMapping("/reservations/{id}/leave")
    public ApiResult<ReservationService.Reservation> leave(@PathVariable long id, HttpServletRequest request) {
        return ApiResult.ok(reservations.tempLeave(id, auth.requireUser(request).id()));
    }

    @PostMapping("/reservations/{id}/end-leave")
    public ApiResult<ReservationService.Reservation> endLeave(@PathVariable long id, HttpServletRequest request) {
        return ApiResult.ok(reservations.endLeave(id, auth.requireUser(request).id()));
    }

    @PostMapping("/reservations/{id}/checkout")
    public ApiResult<ReservationService.BillView> checkout(@PathVariable long id, HttpServletRequest request) {
        return ApiResult.ok(reservations.checkout(id, auth.requireUser(request).id()));
    }

    /** 手工触发超时释放：与定时触发器调用同一段逻辑，重复触发不产生第二条记录。 */
    @PostMapping("/timeout/run")
    public ApiResult<Integer> runTimeout(HttpServletRequest request,
                                         @RequestHeader(value = "X-Trigger-Token", defaultValue = "") String suppliedToken) {
        if (triggerTokenHash.length == 0 || !MessageDigest.isEqual(triggerTokenHash, sha256(suppliedToken))) {
            auth.requireManager(request);
        }
        return ApiResult.ok(reservations.releaseOverdueAll());
    }

    /** 页面上的“云端计算”按钮也走这里，便于演示云函数可用与不可用两种情况。 */
    @PostMapping("/cloud/quote")
    public ApiResult<CloudBillingClient.Quote> quote(@RequestBody QuoteRequest req, HttpServletRequest request) {
        auth.requireManager(request);
        return ApiResult.ok(cloud.quote(req.unitPrice(), req.minutes()));
    }

    /** 部署自检：返回当前云端计费通路（不含任何密钥）。 */
    @GetMapping("/cloud/status")
    public ApiResult<CloudBillingClient.Status> cloudStatus() {
        return ApiResult.ok(cloud.status());
    }
    private static byte[] sha256(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
