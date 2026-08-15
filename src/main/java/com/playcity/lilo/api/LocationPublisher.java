package com.playcity.lilo.api;

import com.playcity.lilo.models.PlayerLocation;

import java.util.List;
import java.util.UUID;

public interface LocationPublisher {

    void sendLocationUpdate(List<PlayerLocation> locations);

    void sendLocationEvent(PlayerLocation location);

    void sendPlayerOffline(UUID playerId, String reason, long timestamp, long sequence);

    void cancelPendingLocation(UUID playerId);

    void setLocationDeliveryListener(LocationDeliveryListener listener);

    interface LocationDeliveryListener {
        void onDelivered(List<PlayerLocation> locations);
    }
}
