package com.studyroom.service;

import com.studyroom.common.BizException;
import com.studyroom.core.BillingMath;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class MonthlyCardService {
    private final JdbcTemplate jdbc;
    private final ClockService clock;
    private final UserService users;
    private final BigDecimal price;

    public MonthlyCardService(JdbcTemplate jdbc, ClockService clock, UserService users,
                              @Value("${app.billing.monthly-card-price}") BigDecimal price) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.users = users;
        this.price = BillingMath.round2(price);
        if (this.price.signum() <= 0) {
            throw new IllegalArgumentException("月卡价格必须大于 0");
        }
    }

    public BigDecimal price() {
        return price;
    }

    @Transactional
    public UserService.User buy(long userId) {
        LocalDateTime now = clock.now();
        LocalDate today = now.toLocalDate();
        LocalDate expiry = today.plusMonths(1).minusDays(1);
        int changed = jdbc.update("""
                UPDATE app_user
                   SET balance = balance - ?, monthly_expire_date = ?
                 WHERE id = ? AND role = 'MEMBER' AND balance >= ?
                   AND (monthly_expire_date IS NULL OR monthly_expire_date < ?)
                """, price, expiry, userId, price, today);
        if (changed == 0) {
            throw new BizException("月卡仍有效或余额不足，无法购买");
        }

        String orderNo = UUID.randomUUID().toString().replace("-", "");
        jdbc.update("""
                INSERT INTO bill_order (order_no, user_id, kind, minutes, unit_price, amount, card_type, source, created_at)
                VALUES (?, ?, 'MONTHLY_CARD', 0, ?, ?, 'MONTHLY', 'LOCAL', ?)
                """, orderNo, userId, price, price, now);
        return users.require(userId);
    }
}
