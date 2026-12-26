package com.pgmanagement.payment.service;

import com.pgmanagement.payment.domain.PgSettings;
import com.pgmanagement.payment.domain.PgSettingsRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;

/** Reads and saves the PG's business settings. There is only ever one settings document. */
@Service
public class SettingsService {

    private final PgSettingsRepository repository;
    private final Clock clock;

    public SettingsService(PgSettingsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public PgSettings get() {
        return repository.findById(PgSettings.ID).orElseGet(() -> PgSettings.defaults(clock.instant()));
    }

    public PgSettings save(String pgName, String address, String phone, String gstNumber,
                           long defaultRentMinor, int dueDay, long lateFeeMinor) {
        PgSettings settings = new PgSettings(pgName, address, phone, gstNumber,
                defaultRentMinor, dueDay, lateFeeMinor, clock.instant());
        return repository.save(settings);
    }
}
