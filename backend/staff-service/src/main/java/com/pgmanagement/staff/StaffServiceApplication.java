package com.pgmanagement.staff;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/** Staff records, roles and what each person is currently assigned to. Owns staff_db. */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.staff", "com.pgmanagement.common"})
public class StaffServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(StaffServiceApplication.class, args);
    }

    @Bean
    Clock businessClock(@Value("${pg.timezone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
