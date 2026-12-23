package com.tomato.live.location.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OfflineSweeper {

    private final LocationStore locationStore;

    @Scheduled(fixedDelay = 5000)
    public void removeOfflineRiders() {

        long removed = locationStore.removeOfflineRiders();

        if (removed > 0) {
            log.debug(
                    "Removed {} offline riders from Redis",
                    removed
            );
        }
    }
}