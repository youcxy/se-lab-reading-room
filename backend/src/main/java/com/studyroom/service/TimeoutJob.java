package com.studyroom.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定期扫描预约，释放已到签到截止时间的座位。
 * 与手工接口 POST /api/timeout/run 调用的是同一段逻辑，重复执行不会产生第二条记录。
 */
@Component
public class TimeoutJob {

    private static final Logger log = LoggerFactory.getLogger(TimeoutJob.class);

    private final ReservationService reservations;

    public TimeoutJob(ReservationService reservations) {
        this.reservations = reservations;
    }

    @Scheduled(fixedDelayString = "${app.billing.timeout-scan-delay-ms:10000}")
    public void scanOverdue() {
        int handled = reservations.releaseOverdueAll();
        if (handled > 0) {
            log.info("超时巡检处理 {} 条预约", handled);
        }
    }
}
