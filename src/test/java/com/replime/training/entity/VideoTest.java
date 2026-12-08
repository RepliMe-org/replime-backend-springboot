package com.replime.training.entity;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoTest {

    @Test
    void videoRetryHelpersUseRetryCountStatusAndBackoff() {
        OffsetDateTime lastRetryAt = OffsetDateTime.parse("2026-07-01T13:00:00+03:00");
        Video retryable = Video.builder()
                .syncStatus(SyncStatus.FAILED)
                .retryCount(2)
                .maxRetries(3)
                .lastRetryAt(lastRetryAt)
                .build();
        Video exhausted = Video.builder()
                .syncStatus(SyncStatus.DEAD)
                .retryCount(3)
                .maxRetries(3)
                .lastRetryAt(lastRetryAt)
                .build();

        assertTrue(retryable.hasRetriesLeft());
        assertFalse(exhausted.hasRetriesLeft());
        assertFalse(retryable.isPermanentlyFailed());
        assertTrue(exhausted.isPermanentlyFailed());
        assertEquals(lastRetryAt.plusMinutes(4), retryable.nextRetryEligibleAt());
    }

    @Test
    void videoBuilderDefaultsRetryCounters() {
        Video video = Video.builder().build();

        assertEquals(0, video.getRetryCount());
        assertEquals(3, video.getMaxRetries());
    }
}
