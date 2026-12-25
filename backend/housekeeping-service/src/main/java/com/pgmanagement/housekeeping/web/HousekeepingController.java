package com.pgmanagement.housekeeping.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.housekeeping.domain.CleaningStatus;
import com.pgmanagement.housekeeping.domain.CleaningTask;
import com.pgmanagement.housekeeping.service.HousekeepingService;
import com.pgmanagement.housekeeping.web.HousekeepingDtos.AssignRequest;
import com.pgmanagement.housekeeping.web.HousekeepingDtos.CancelRequest;
import com.pgmanagement.housekeeping.web.HousekeepingDtos.CompleteRequest;
import com.pgmanagement.housekeeping.web.HousekeepingDtos.CreateRequest;
import com.pgmanagement.housekeeping.web.HousekeepingDtos.TaskResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/cleaning-tasks")
@Validated
public class HousekeepingController {

    private static final int MAX_PAGE_SIZE = 100;

    private final HousekeepingService housekeeping;

    public HousekeepingController(HousekeepingService housekeeping) {
        this.housekeeping = housekeeping;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public TaskResponse create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
        return TaskResponse.from(housekeeping.create(request.roomId(), request.roomCode(), request.priority(),
                request.scheduledFor(), actor(jwt)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HOUSEKEEPING_STAFF')")
    public PageResponse<TaskResponse> list(@RequestParam(required = false) CleaningStatus status,
                                           @RequestParam(required = false) String staffId,
                                           @RequestParam(required = false) String roomId,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageResponse<CleaningTask> result =
                housekeeping.list(status, staffId, roomId, Math.max(page, 0), safeSize);
        return PageResponse.of(result.content().stream().map(TaskResponse::from).toList(),
                result.page(), result.size(), result.totalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HOUSEKEEPING_STAFF')")
    public TaskResponse get(@PathVariable String id) {
        return TaskResponse.from(housekeeping.get(id));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public TaskResponse assign(@PathVariable String id, @Valid @RequestBody AssignRequest request) {
        return TaskResponse.from(housekeeping.assign(id, request.staffId()));
    }

    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HOUSEKEEPING_STAFF')")
    public TaskResponse start(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        return TaskResponse.from(housekeeping.start(id, actor(jwt), privileged(jwt)));
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','HOUSEKEEPING_STAFF')")
    public TaskResponse complete(@PathVariable String id, @RequestBody(required = false) CompleteRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        String remarks = request == null ? null : request.remarks();
        return TaskResponse.from(housekeeping.complete(id, remarks, actor(jwt), privileged(jwt)));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public TaskResponse cancel(@PathVariable String id, @Valid @RequestBody CancelRequest request) {
        return TaskResponse.from(housekeeping.cancel(id, request.reason()));
    }

    @GetMapping("/report")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public HousekeepingService.Report report(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "'to' must not be before 'from'");
        }
        return housekeeping.report(from, to);
    }

    static boolean privileged(Jwt jwt) {
        List<String> roles = jwt == null ? List.of() : jwt.getClaimAsStringList("roles");
        return roles != null && (roles.contains("ADMIN") || roles.contains("MANAGER"));
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
