package com.tomato.live.dispatch.service;

import com.tomato.live.dispatch.config.RabbitConstants;
import com.tomato.live.dispatch.dto.DispatchMessage;
import com.tomato.live.dispatch.entity.OutboxEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class RabbitMessagePublisher {

    private static final long CONFIRM_TIMEOUT_SECONDS = 5;

    private final RabbitTemplate rabbitTemplate;

    private final ObjectMapper objectMapper;

    public void publish(OutboxEvent event) throws Exception {

        DispatchMessage payload = new DispatchMessage(
                event.getId(),
                event.getEventType(),
                event.getAggregateId()
        );

        byte[] body = objectMapper.writeValueAsBytes(payload);

        MessageProperties properties = new MessageProperties();

        properties.setContentType(
                MessageProperties.CONTENT_TYPE_JSON
        );

        properties.setContentEncoding("UTF-8");

        properties.setDeliveryMode(
                MessageDeliveryMode.PERSISTENT
        );

        properties.setMessageId(
                event.getId().toString()
        );

        properties.setCorrelationId(
                event.getId().toString()
        );

        Message message = new Message(body, properties);

        CorrelationData correlationData =
                new CorrelationData(
                        event.getId().toString()
                );

        String routingKey = switch (event.getEventType()) {

            case DISPATCH_ORDER ->
                    RabbitConstants.DISPATCH_ROUTING_KEY;

            case RETRY_DISPATCH ->
                    RabbitConstants.RETRY_ROUTING_KEY;

            case EXPIRE_OFFER ->
                    RabbitConstants.OFFER_WAIT_ROUTING_KEY;
        };

        rabbitTemplate.send(
                RabbitConstants.EXCHANGE,
                routingKey,
                message,
                correlationData
        );

        CorrelationData.Confirm confirmation =
                correlationData.getFuture().get(
                        CONFIRM_TIMEOUT_SECONDS,
                        TimeUnit.SECONDS
                );

        if (!confirmation.ack()) {

            throw new IllegalStateException(
                    "RabbitMQ rejected message: "
                            + confirmation.reason()
            );
        }

        if (correlationData.getReturned() != null) {

            throw new IllegalStateException(
                    "RabbitMQ could not route message: "
                            + correlationData
                            .getReturned()
                            .getReplyText()
            );
        }
    }
}