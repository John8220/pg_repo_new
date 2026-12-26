package com.pgmanagement.payment.web;

import com.pgmanagement.payment.domain.PgSettings;
import com.pgmanagement.payment.service.SettingsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** PG business settings. Managers can read them; only admins can change them. */
@RestController
@RequestMapping("/api/settings")
@Validated
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public SettingsResponse get() {
        return SettingsResponse.from(settings.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public SettingsResponse update(@Valid @RequestBody SettingsRequest request) {
        return SettingsResponse.from(settings.save(
                request.pgName().trim(),
                blankToEmpty(request.address()),
                blankToEmpty(request.phone()),
                blankToEmpty(request.gstNumber()).toUpperCase(),
                request.defaultRentMinor(),
                request.dueDay(),
                request.lateFeeMinor()));
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    public record SettingsRequest(
            @jakarta.validation.constraints.NotBlank
            @jakarta.validation.constraints.Size(max = 120)
            @jakarta.validation.constraints.Pattern(regexp = "(?=(?:.*\\p{L}){2})[\\p{L}\\p{N}][\\p{L}\\p{N} .,'()/&-]*",
                    message = "use letters, numbers and . , ' ( ) / & - only, with at least two letters")
            String pgName,
            @jakarta.validation.constraints.Size(max = 300) String address,
            @jakarta.validation.constraints.Pattern(regexp = "^$|^[+0-9 ()-]{6,20}$", message = "must be a phone number") String phone,
            @jakarta.validation.constraints.Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                    message = "must be a 15-character GST number") String gstNumber,
            @jakarta.validation.constraints.PositiveOrZero long defaultRentMinor,
            @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(28) int dueDay,
            @jakarta.validation.constraints.PositiveOrZero long lateFeeMinor) {
    }

    public record SettingsResponse(String pgName, String address, String phone, String gstNumber,
                                   long defaultRentMinor, int dueDay, long lateFeeMinor, String updatedAt) {

        static SettingsResponse from(PgSettings s) {
            return new SettingsResponse(s.getPgName(), s.getAddress(), s.getPhone(), s.getGstNumber(),
                    s.getDefaultRentMinor(), s.getDueDay(), s.getLateFeeMinor(),
                    s.getUpdatedAt() == null ? null : s.getUpdatedAt().toString());
        }
    }
}
