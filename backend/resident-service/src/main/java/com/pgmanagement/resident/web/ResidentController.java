package com.pgmanagement.resident.web;

import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.resident.domain.Resident;
import com.pgmanagement.resident.domain.ResidentStatus;
import com.pgmanagement.resident.service.CheckInService;
import com.pgmanagement.resident.service.CheckOutService;
import com.pgmanagement.resident.service.ResidentService;
import com.pgmanagement.resident.web.ResidentDtos.CheckInRequest;
import com.pgmanagement.resident.web.ResidentDtos.CheckOutRequest;
import com.pgmanagement.resident.web.ResidentDtos.HistoryResponse;
import com.pgmanagement.resident.web.ResidentDtos.RegisterRequest;
import com.pgmanagement.resident.web.ResidentDtos.ResidentResponse;
import com.pgmanagement.resident.web.ResidentDtos.UpdateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/residents")
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class ResidentController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int ACTIVE_LIST_LIMIT = 500;

    private final ResidentService residents;
    private final CheckInService checkIns;
    private final CheckOutService checkOuts;

    public ResidentController(ResidentService residents, CheckInService checkIns, CheckOutService checkOuts) {
        this.residents = residents;
        this.checkIns = checkIns;
        this.checkOuts = checkOuts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResidentResponse register(@Valid @RequestBody RegisterRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        Resident r = residents.register(request.profile(), request.idProofType(), request.idNumber(), actor(jwt));
        return ResidentResponse.from(r);
    }

    @GetMapping
    public PageResponse<ResidentResponse> list(@RequestParam(required = false) ResidentStatus status,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        ResidentService.ResidentPage result = residents.list(status, Math.max(page, 0), safeSize);
        return PageResponse.of(result.content().stream().map(ResidentResponse::from).toList(),
                Math.max(page, 0), safeSize, result.total());
    }

    /** Residents currently checked in. */
    @GetMapping("/active")
    public List<ResidentResponse> active() {
        return residents.list(ResidentStatus.CHECKED_IN, 0, ACTIVE_LIST_LIMIT).content().stream()
                .map(ResidentResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ResidentResponse get(@PathVariable String id) {
        return ResidentResponse.from(residents.get(id));
    }

    @PutMapping("/{id}")
    public ResidentResponse update(@PathVariable String id, @Valid @RequestBody UpdateRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return ResidentResponse.from(residents.update(id, request.profile(), actor(jwt)));
    }

    @GetMapping("/{id}/history")
    public List<HistoryResponse> history(@PathVariable String id) {
        return residents.historyOf(id).stream().map(HistoryResponse::from).toList();
    }

    @PostMapping("/{id}/check-in")
    public ResidentResponse checkIn(@PathVariable String id, @Valid @RequestBody CheckInRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return ResidentResponse.from(
                checkIns.checkIn(id, request.bedId(), request.checkInDate(), actor(jwt)));
    }

    @PostMapping("/{id}/check-out")
    public ResidentResponse checkOut(@PathVariable String id, @RequestBody(required = false) CheckOutRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        LocalDate date = request == null ? null : request.checkOutDate();
        return ResidentResponse.from(checkOuts.checkOut(id, date, actor(jwt)));
    }

    private static String actor(Jwt jwt) {
        return jwt == null ? "system" : jwt.getSubject();
    }
}
