package com.tomato.live.dispatch.listener;

import com.rabbitmq.client.Channel;
import com.tomato.live.dispatch.config.RabbitConstants;
import com.tomato.live.dispatch.dto.DispatchMessage;
import com.tomato.live.dispatch.service.DispatchService;
import com.tomato.live.dispatch.service.OfferService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchMessageListener {

    private final DispatchService dispatchService;

    private final OfferService offerService;

    private final ObjectMapper objectMapper;

    @RabbitListener(queues = RabbitConstants.DISPATCH_QUEUE)
    public void handleDispatch(
            Message message,
            Channel channel
    ) throws IOException {

        processMessage(message, channel, false);
    }

    @RabbitListener(queues = RabbitConstants.OFFER_EXPIRED_QUEUE)
    public void handleOfferExpiration(
            Message message,
            Channel channel
    ) throws IOException {

        processMessage(message, channel, true);
    }

    private void processMessage(
            Message message,
            Channel channel,
            boolean expirationQueue
    ) throws IOException {

        long deliveryTag = message
                .getMessageProperties()
                .getDeliveryTag();

        try {

            DispatchMessage payload =
                    objectMapper.readValue(
                            message.getBody(),
                            DispatchMessage.class
                    );

            validateMessage(payload);

            switch (payload.eventType()) {

                case DISPATCH_ORDER, RETRY_DISPATCH -> {

                    if (expirationQueue) {

                        throw new IllegalArgumentException(
                                "Dispatch event received "
                                        + "on expiration queue"
                        );
                    }

                    dispatchService.dispatchOrder(
                            payload.aggregateId()
                    );
                }

                case EXPIRE_OFFER -> {

                    if (!expirationQueue) {

                        throw new IllegalArgumentException(
                                "Expiration event received "
                                        + "on dispatch queue"
                        );
                    }

                    offerService.expireOffer(
                            payload.aggregateId()
                    );
                }
            }

        } catch (Exception exception) {

            log.error(
                    "Failed to process RabbitMQ message {}",
                    message.getMessageProperties()
                            .getMessageId(),
                    exception
            );

            // Send failed messages to the dead-letter queue.
            channel.basicNack(
                    deliveryTag,
                    false,
                    false
            );

            return;
        }

        // Acknowledge only after the service transaction commits.
        channel.basicAck(deliveryTag, false);
    }

    private void validateMessage(DispatchMessage payload) {

        if (payload == null
                || payload.eventId() == null
                || payload.eventType() == null
                || payload.aggregateId() == null) {

            throw new IllegalArgumentException(
                    "Invalid dispatch message"
            );
        }
    }
}