package com.pgmanagement.notification.web;

import com.pgmanagement.notification.domain.NotificationStatus;
import com.pgmanagement.notification.service.NotificationService;
import com.pgmanagement.notification.web.NotificationDtos.NotificationResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public List<NotificationResponse> recent(@RequestParam(required = false) NotificationStatus status) {
        return notifications.recent(status).stream().map(NotificationResponse::from).toList();
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public NotificationResponse retry(@PathVariable String id) {
        return NotificationResponse.from(notifications.retry(id));
    }
}
