package com.tomato.live.dispatch.scheduler;

import com.tomato.live.dispatch.repository.RiderOfferRepository;
import com.tomato.live.dispatch.service.DispatchService;
import com.tomato.live.dispatch.service.OfferService;
import com.tomato.live.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchRecoveryScheduler {

    private static final int BATCH_SIZE = 100;

    private final OrderRepository orderRepository;

    private final RiderOfferRepository riderOfferRepository;

    private final DispatchService dispatchService;

    private final OfferService offerService;

    @Scheduled(
            fixedDelayString =
                    "${tomato.dispatch.recovery-interval-ms:10000}"
    )
    public void recoverDispatch() {

        recoverExpiredOffers();

        recoverWaitingOrders();
    }

    private void recoverExpiredOffers() {

        List<UUID> expiredOfferIds =
                riderOfferRepository
                        .findExpiredPendingOfferIds(
                                BATCH_SIZE
                        );

        for (UUID offerId : expiredOfferIds) {

            try {

                offerService.expireOffer(offerId);

            } catch (Exception exception) {

                log.error(
                        "Failed to recover expired offer {}",
                        offerId,
                        exception
                );
            }
        }
    }

    private void recoverWaitingOrders() {

        List<UUID> orderIds =
                orderRepository.findDispatchableOrderIds(
                        BATCH_SIZE
                );

        for (UUID orderId : orderIds) {

            try {

                dispatchService.dispatchOrder(orderId);

            } catch (Exception exception) {

                log.error(
                        "Failed to recover dispatch for order {}",
                        orderId,
                        exception
                );
            }
        }
    }
}