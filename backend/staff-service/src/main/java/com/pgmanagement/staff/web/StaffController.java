package com.pgmanagement.staff.web;

import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.staff.domain.Assignment;
import com.pgmanagement.staff.domain.StaffMember;
import com.pgmanagement.staff.domain.StaffRole;
import com.pgmanagement.staff.service.StaffService;
import com.pgmanagement.staff.web.StaffDtos.AssignRequest;
import com.pgmanagement.staff.web.StaffDtos.AssignmentResponse;
import com.pgmanagement.staff.web.StaffDtos.CreateRequest;
import com.pgmanagement.staff.web.StaffDtos.RenameRequest;
import com.pgmanagement.staff.web.StaffDtos.RoleRequest;
import com.pgmanagement.staff.web.StaffDtos.StaffResponse;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/staff")
@Validated
public class StaffController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StaffService staff;

    public StaffController(StaffService staff) {
        this.staff = staff;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public StaffResponse create(@Valid @RequestBody CreateRequest request) {
        return StaffResponse.from(staff.create(request.userId(), request.employeeCode(), request.name(), request.role()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PageResponse<StaffResponse> list(@RequestParam(required = false) StaffRole role,
                                            @RequestParam(required = false) Boolean active,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageResponse<StaffMember> result = staff.list(role, active, Math.max(page, 0), safeSize);
        return PageResponse.of(result.content().stream().map(StaffResponse::from).toList(),
                result.page(), result.size(), result.totalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public StaffResponse get(@PathVariable String id) {
        return StaffResponse.from(staff.get(id));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StaffResponse rename(@PathVariable String id, @Valid @RequestBody RenameRequest request) {
        return StaffResponse.from(staff.rename(id, request.name()));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public StaffResponse changeRole(@PathVariable String id, @Valid @RequestBody RoleRequest request) {
        return StaffResponse.from(staff.changeRole(id, request.role()));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public StaffResponse deactivate(@PathVariable String id) {
        return StaffResponse.from(staff.deactivate(id));
    }

    @PostMapping("/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AssignmentResponse assign(@PathVariable String id, @Valid @RequestBody AssignRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        return AssignmentResponse.from(staff.assign(id, request.type(), request.refId(), actor(jwt)));
    }

    @PatchMapping("/assignments/{refId}/unassign")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AssignmentResponse unassign(@PathVariable String refId) {
        return AssignmentResponse.from(staff.unassign(refId));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PageResponse<AssignmentResponse> history(@PathVariable String id,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        var result = staff.history(id, Math.max(page, 0), safeSize);
        return PageResponse.of(result.map(AssignmentResponse::from).getContent(),
                Math.max(page, 0), safeSize, result.getTotalElements());
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
