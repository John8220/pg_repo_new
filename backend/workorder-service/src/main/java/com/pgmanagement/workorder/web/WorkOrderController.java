package com.pgmanagement.workorder.web;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.WorkOrder;
import com.pgmanagement.workorder.domain.WorkOrderStatus;
import com.pgmanagement.workorder.service.WorkOrderService;
import com.pgmanagement.workorder.web.WorkOrderDtos.AssignRequest;
import com.pgmanagement.workorder.web.WorkOrderDtos.CancelRequest;
import com.pgmanagement.workorder.web.WorkOrderDtos.CompleteRequest;
import com.pgmanagement.workorder.web.WorkOrderDtos.CreateRequest;
import com.pgmanagement.workorder.web.WorkOrderDtos.PriorityRequest;
import com.pgmanagement.workorder.web.WorkOrderDtos.WorkOrderResponse;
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
@RequestMapping("/api/work-orders")
@Validated
public class WorkOrderController {

    private static final int MAX_PAGE_SIZE = 100;

    private final WorkOrderService workOrders;

    public WorkOrderController(WorkOrderService workOrders) {
        this.workOrders = workOrders;
    }

    /** Residents cannot file yet: no link exists from a login account to a resident record. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderResponse create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
        WorkOrder order = workOrders.create(request.residentId(), request.roomId(), request.category(),
                request.priority(), request.title(), request.description(), actor(jwt));
        return WorkOrderResponse.from(order);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','MAINTENANCE_STAFF')")
    public PageResponse<WorkOrderResponse> list(@RequestParam(required = false) WorkOrderStatus status,
                                                @RequestParam(required = false) Category category,
                                                @RequestParam(required = false) String technicianId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageResponse<WorkOrder> result =
                workOrders.list(status, category, technicianId, Math.max(page, 0), safeSize);
        return PageResponse.of(result.content().stream().map(WorkOrderResponse::from).toList(),
                result.page(), result.size(), result.totalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','MAINTENANCE_STAFF')")
    public WorkOrderResponse get(@PathVariable String id) {
        return WorkOrderResponse.from(workOrders.get(id));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderResponse assign(@PathVariable String id, @Valid @RequestBody AssignRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return WorkOrderResponse.from(workOrders.assign(id, request.technicianId(), actor(jwt)));
    }

    @PatchMapping("/{id}/priority")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderResponse priority(@PathVariable String id, @Valid @RequestBody PriorityRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        return WorkOrderResponse.from(workOrders.changePriority(id, request.priority(), actor(jwt)));
    }

    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','MAINTENANCE_STAFF')")
    public WorkOrderResponse start(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        return WorkOrderResponse.from(workOrders.start(id, actor(jwt), privileged(jwt)));
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','MAINTENANCE_STAFF')")
    public WorkOrderResponse complete(@PathVariable String id, @Valid @RequestBody(required = false) CompleteRequest request,
                                      @AuthenticationPrincipal Jwt jwt) {
        String remarks = request == null ? null : request.remarks();
        return WorkOrderResponse.from(workOrders.complete(id, remarks, actor(jwt), privileged(jwt)));
    }

    @PatchMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderResponse close(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        return WorkOrderResponse.from(workOrders.close(id, actor(jwt)));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderResponse cancel(@PathVariable String id, @Valid @RequestBody CancelRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return WorkOrderResponse.from(workOrders.cancel(id, request.reason(), actor(jwt)));
    }

    @GetMapping("/report")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public WorkOrderService.Report report(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "'to' must not be before 'from'");
        }
        return workOrders.report(from, to);
    }

    static boolean privileged(Jwt jwt) {
        List<String> roles = jwt == null ? List.of() : jwt.getClaimAsStringList("roles");
        return roles != null && (roles.contains("ADMIN") || roles.contains("MANAGER"));
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
