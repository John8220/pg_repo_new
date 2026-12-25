package com.pgmanagement.attendance;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Daily attendance for residents (present, absent, or on leave). Owns attendance_db.
 * One record per resident per day, enforced by a unique index.
 */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.attendance", "com.pgmanagement.common"})
public class AttendanceServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AttendanceServiceApplication.class, args);
    }

    /** The business clock. "Today" means today in the property's time zone, not the server's. */
    @Bean
    Clock businessClock(@Value("${pg.timezone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
