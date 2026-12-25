package com.pgmanagement.workorder;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/** Maintenance complaints from residents, through technician assignment to completion. Owns workorder_db. */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.workorder", "com.pgmanagement.common"})
public class WorkOrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkOrderServiceApplication.class, args);
    }

    @Bean
    Clock businessClock(@Value("${pg.timezone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
