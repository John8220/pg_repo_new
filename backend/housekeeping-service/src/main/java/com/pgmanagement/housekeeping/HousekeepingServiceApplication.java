package com.pgmanagement.housekeeping;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/** Cleaning tasks per room, staff assignment and completion reports. Owns housekeeping_db. */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.housekeeping", "com.pgmanagement.common"})
public class HousekeepingServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(HousekeepingServiceApplication.class, args);
    }

    @Bean
    Clock businessClock(@Value("${pg.timezone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
