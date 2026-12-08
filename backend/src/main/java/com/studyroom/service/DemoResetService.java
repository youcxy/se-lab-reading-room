package com.studyroom.service;

import com.studyroom.common.BizException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;

@Service
public class DemoResetService {
    private static final Set<String> DEMO_ACCOUNTS =
            Set.of("s001", "s002", "s003", "s004", "s005", "s006", "m001", "a001");

    private final JdbcTemplate jdbc;
    private final ClockService clock;

    public DemoResetService(JdbcTemplate jdbc, ClockService clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public void reset() {
        var accounts = jdbc.queryForList("SELECT login FROM app_user", String.class);
        if (!Set.copyOf(accounts).equals(DEMO_ACCOUNTS)) {
            throw new BizException("当前用户与演示账号清单不一致，无法恢复");
        }

        jdbc.update("DELETE FROM reservation");
        jdbc.update("DELETE FROM bill_order");
        jdbc.update("DELETE FROM credit_log");
        jdbc.update("DELETE FROM complaint");
        jdbc.update("DELETE FROM price_change");
        jdbc.update("UPDATE seat SET status = 'FREE', current_user_id = NULL, leave_flag = 0");
        jdbc.update("UPDATE room SET current_price = base_price");

        clock.reset();
        LocalDate today = clock.now().toLocalDate();
        jdbc.update("""
                UPDATE app_user
                   SET credit = CASE WHEN login = 's005' THEN 55 ELSE 100 END,
                       balance = CASE
                           WHEN login = 's006' THEN -5.00
                           WHEN login IN ('m001', 'a001') THEN 0.00
                           ELSE 200.00
                       END,
                       monthly_expire_date = CASE WHEN login = 's003' THEN ? ELSE NULL END,
                       day_pass_date = CASE WHEN login = 's004' THEN ? ELSE NULL END
                """, today.plusDays(30), today);
    }
}
