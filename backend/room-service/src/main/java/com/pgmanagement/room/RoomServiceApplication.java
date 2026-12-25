package com.pgmanagement.room;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Owns rooms and beds. Allocation is atomic at the database level: a bed moves from AVAILABLE to OCCUPIED
 * only if it is still AVAILABLE, so two requests for the same bed cannot both win.
 */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.room", "com.pgmanagement.common"})
@EnableScheduling
public class RoomServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RoomServiceApplication.class, args);
    }
}
