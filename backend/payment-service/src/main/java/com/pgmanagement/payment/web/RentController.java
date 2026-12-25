package com.pgmanagement.payment.web;

import com.pgmanagement.payment.service.RentService;
import com.pgmanagement.payment.web.PaymentDtos.GenerateRequest;
import com.pgmanagement.payment.web.PaymentDtos.GenerationResponse;
import com.pgmanagement.payment.web.PaymentDtos.RentPlanRequest;
import com.pgmanagement.payment.web.PaymentDtos.RentPlanResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Rent plans and manual rent generation. Managers and admins only. */
@RestController
@RequestMapping("/api/rent")
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class RentController {

    private final RentService rent;

    public RentController(RentService rent) {
        this.rent = rent;
    }

    /** Sets or changes the monthly rent. A change applies to invoices issued after it, not to ones already issued. */
    @PutMapping("/plans/{residentId}")
    public RentPlanResponse setPlan(@PathVariable String residentId, @Valid @RequestBody RentPlanRequest request) {
        return RentPlanResponse.from(rent.setMonthlyRent(residentId, request.monthlyRentMinor()));
    }

    @GetMapping("/plans/{residentId}")
    public RentPlanResponse plan(@PathVariable String residentId) {
        return RentPlanResponse.from(rent.plan(residentId));
    }

    /** Issues the month's invoices now. Safe to repeat: residents already invoiced are skipped. */
    @PostMapping("/generate")
    public GenerationResponse generate(@Valid @RequestBody GenerateRequest request) {
        return GenerationResponse.from(rent.generateMonth(PaymentController.parseMonth(request.month())));
    }
}
