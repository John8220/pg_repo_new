package com.pgmanagement.payment.service;

import com.pgmanagement.payment.domain.PgSettings;
import com.pgmanagement.payment.domain.PgSettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettingsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-26T00:00:00Z");

    @Mock
    PgSettingsRepository repository;

    @Test
    void returnsDefaultsWhenNothingIsSavedYet() {
        when(repository.findById(PgSettings.ID)).thenReturn(Optional.empty());
        SettingsService service = new SettingsService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        PgSettings s = service.get();

        assertThat(s.getPgName()).isEmpty();
        assertThat(s.getDueDay()).isEqualTo(5);
        assertThat(s.getDefaultRentMinor()).isZero();
    }

    @Test
    void savesTheSingleSettingsDocumentWithItsFixedId() {
        when(repository.save(any(PgSettings.class))).thenAnswer(inv -> inv.getArgument(0));
        SettingsService service = new SettingsService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

        PgSettings saved = service.save("Green Nest PG", "12 MG Road", "+91 98765 43210", "",
                850000L, 5, 50000L);

        ArgumentCaptor<PgSettings> captor = ArgumentCaptor.forClass(PgSettings.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(PgSettings.ID);
        assertThat(saved.getPgName()).isEqualTo("Green Nest PG");
        assertThat(saved.getDefaultRentMinor()).isEqualTo(850000L);
        assertThat(ReflectionTestUtils.getField(saved, "updatedAt")).isEqualTo(NOW);
    }
}
