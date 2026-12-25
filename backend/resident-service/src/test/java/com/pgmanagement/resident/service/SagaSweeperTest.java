package com.pgmanagement.resident.service;

import com.pgmanagement.resident.domain.SagaInstance;
import com.pgmanagement.resident.domain.SagaInstance.Status;
import com.pgmanagement.resident.domain.SagaInstance.Type;
import com.pgmanagement.resident.domain.SagaRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SagaSweeperTest {

    @Test
    void abandonedRunningSagasAreMarkedFailed() {
        SagaRepository sagas = mock(SagaRepository.class);
        SagaInstance stale = new SagaInstance(Type.ASSIGN_AND_CHECK_IN, "res-1", "bed-1");
        when(sagas.findByStatusAndUpdatedAtBefore(eq(Status.RUNNING), any())).thenReturn(List.of(stale));

        int marked = new SagaSweeper(sagas).sweep();

        assertThat(marked).isEqualTo(1);
        assertThat(stale.getStatus()).isEqualTo(Status.FAILED);
        assertThat(stale.getLastError()).contains("bed-1");
        verify(sagas).save(stale);
    }

    @Test
    void nothingStaleMeansNothingChanged() {
        SagaRepository sagas = mock(SagaRepository.class);
        when(sagas.findByStatusAndUpdatedAtBefore(any(), any())).thenReturn(List.of());

        assertThat(new SagaSweeper(sagas).sweep()).isZero();
    }
}
