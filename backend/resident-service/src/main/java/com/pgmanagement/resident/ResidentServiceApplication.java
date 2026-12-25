package com.pgmanagement.resident;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Residents and the check-in and check-out workflows. Bed assignment belongs to the Room Service, so check-in
 * is a saga: allocate the bed remotely, then record the check-in locally, and undo the allocation if the local step fails.
 */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.resident", "com.pgmanagement.common"})
@EnableFeignClients
@EnableScheduling
public class ResidentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ResidentServiceApplication.class, args);
    }
}
