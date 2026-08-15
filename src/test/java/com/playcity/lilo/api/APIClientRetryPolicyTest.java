package com.playcity.lilo.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class APIClientRetryPolicyTest {

    @Test
    void retriesOnlyTransientHttpStatuses() {
        assertTrue(APIClient.isRetryableStatus(408));
        assertTrue(APIClient.isRetryableStatus(425));
        assertTrue(APIClient.isRetryableStatus(429));
        assertTrue(APIClient.isRetryableStatus(500));
        assertTrue(APIClient.isRetryableStatus(503));

        assertFalse(APIClient.isRetryableStatus(400));
        assertFalse(APIClient.isRetryableStatus(401));
        assertFalse(APIClient.isRetryableStatus(403));
        assertFalse(APIClient.isRetryableStatus(404));
    }

    @Test
    void exponentialDelayIsCapped() {
        assertEquals(1000L, APIClient.exponentialDelayMillis(1000L, 30_000L, 1));
        assertEquals(2000L, APIClient.exponentialDelayMillis(1000L, 30_000L, 2));
        assertEquals(8000L, APIClient.exponentialDelayMillis(1000L, 30_000L, 4));
        assertEquals(30_000L, APIClient.exponentialDelayMillis(1000L, 30_000L, 10));
    }
}
