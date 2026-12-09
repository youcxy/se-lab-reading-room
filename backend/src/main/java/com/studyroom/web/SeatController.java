package com.studyroom.web;

import com.studyroom.common.ApiResult;
import com.studyroom.service.ReservationService;
import com.studyroom.service.SeatService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 座位图与预约。 */
@RestController
@RequestMapping("/api")
public class SeatController {

    public record MaintenanceRequest(boolean maintenance) {
    }

    private final SeatService seats;
    private final ReservationService reservations;
    private final SessionAuth auth;

    public SeatController(SeatService seats, ReservationService reservations, SessionAuth auth) {
        this.seats = seats;
        this.reservations = reservations;
        this.auth = auth;
    }

    @GetMapping("/room")
    public ApiResult<Map<String, Object>> room() {
        SeatService.Room room = seats.room();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", room.id());
        body.put("name", room.name());
        body.put("seatCount", room.seatCount());
        body.put("basePrice", room.basePrice());
        body.put("currentPrice", room.currentPrice());
        body.put("occupied", seats.occupiedCount());
        body.put("total", seats.totalCount());
        return ApiResult.ok(body);
    }

    @GetMapping("/seats")
    public ApiResult<List<SeatService.Seat>> seats() {
        return ApiResult.ok(seats.seats());
    }

    @PutMapping("/seats/{seatId}/maintenance")
    public ApiResult<Void> maintenance(@PathVariable long seatId, @RequestBody MaintenanceRequest body,
                                       HttpServletRequest request) {
        if (!"ADMIN".equals(auth.requireUser(request).role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅管理员可维护座位");
        }
        seats.setMaintenance(seatId, body.maintenance());
        return ApiResult.ok();
    }

    @PostMapping("/seats/{seatId}/reserve")
    public ApiResult<ReservationService.Reservation> reserve(@PathVariable long seatId,
                                                             HttpServletRequest request) {
        return ApiResult.ok(reservations.reserve(auth.requireUser(request).id(), seatId));
    }
}
