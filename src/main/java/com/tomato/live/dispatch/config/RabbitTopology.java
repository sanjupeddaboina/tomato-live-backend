package com.tomato.live.dispatch.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class RabbitTopology {

    @Bean
    public Declarables dispatchTopology(
            @Value("${tomato.dispatch.retry-delay-seconds:5}")
            int retryDelaySeconds,

            @Value("${tomato.dispatch.offer-timeout-seconds:30}")
            int offerTimeoutSeconds
    ) {

        int retryDelayMillis =
                toPositiveMilliseconds(retryDelaySeconds);

        int offerTimeoutMillis =
                toPositiveMilliseconds(offerTimeoutSeconds);

        // Durable direct exchange
        DirectExchange exchange = new DirectExchange(
                RabbitConstants.EXCHANGE,
                true,
                false
        );

        // Main dispatch queue
        Queue dispatchQueue = QueueBuilder
                .durable(RabbitConstants.DISPATCH_QUEUE)
                .deadLetterExchange(RabbitConstants.EXCHANGE)
                .deadLetterRoutingKey(
                        RabbitConstants.DEAD_ROUTING_KEY
                )
                .build();

        // Retry delay queue
        Queue retryQueue = QueueBuilder
                .durable(RabbitConstants.DISPATCH_RETRY_QUEUE)
                .ttl(retryDelayMillis)
                .deadLetterExchange(RabbitConstants.EXCHANGE)
                .deadLetterRoutingKey(
                        RabbitConstants.DISPATCH_ROUTING_KEY
                )
                .build();

        // Offer acceptance delay queue
        Queue offerWaitQueue = QueueBuilder
                .durable(RabbitConstants.OFFER_WAIT_QUEUE)
                .ttl(offerTimeoutMillis)
                .deadLetterExchange(RabbitConstants.EXCHANGE)
                .deadLetterRoutingKey(
                        RabbitConstants.OFFER_EXPIRED_ROUTING_KEY
                )
                .build();

        // Expired offer processing queue
        Queue offerExpiredQueue = QueueBuilder
                .durable(RabbitConstants.OFFER_EXPIRED_QUEUE)
                .deadLetterExchange(RabbitConstants.EXCHANGE)
                .deadLetterRoutingKey(
                        RabbitConstants.DEAD_ROUTING_KEY
                )
                .build();

        // Dead-letter queue
        Queue deadQueue = QueueBuilder
                .durable(RabbitConstants.DEAD_QUEUE)
                .build();

        // Queue bindings
        Binding dispatchBinding = BindingBuilder
                .bind(dispatchQueue)
                .to(exchange)
                .with(RabbitConstants.DISPATCH_ROUTING_KEY);

        Binding retryBinding = BindingBuilder
                .bind(retryQueue)
                .to(exchange)
                .with(RabbitConstants.RETRY_ROUTING_KEY);

        Binding offerWaitBinding = BindingBuilder
                .bind(offerWaitQueue)
                .to(exchange)
                .with(RabbitConstants.OFFER_WAIT_ROUTING_KEY);

        Binding offerExpiredBinding = BindingBuilder
                .bind(offerExpiredQueue)
                .to(exchange)
                .with(RabbitConstants.OFFER_EXPIRED_ROUTING_KEY);

        Binding deadBinding = BindingBuilder
                .bind(deadQueue)
                .to(exchange)
                .with(RabbitConstants.DEAD_ROUTING_KEY);

        return new Declarables(
                exchange,

                dispatchQueue,
                retryQueue,
                offerWaitQueue,
                offerExpiredQueue,
                deadQueue,

                dispatchBinding,
                retryBinding,
                offerWaitBinding,
                offerExpiredBinding,
                deadBinding
        );
    }

    private int toPositiveMilliseconds(int seconds) {

        if (seconds <= 0) {
            throw new IllegalArgumentException(
                    "RabbitMQ delay must be positive"
            );
        }

        return Math.multiplyExact(seconds, 1000);
    }

    @Bean
    public ApplicationRunner initializeRabbitTopology(
            AmqpAdmin amqpAdmin,
            Declarables dispatchTopology
    ) {
        return args -> {

            for (DirectExchange exchange :
                    dispatchTopology.getDeclarablesByType(
                            DirectExchange.class)) {
                amqpAdmin.declareExchange(exchange);
            }

            for (Queue queue :
                    dispatchTopology.getDeclarablesByType(
                            Queue.class)) {
                amqpAdmin.declareQueue(queue);
            }

            for (Binding binding :
                    dispatchTopology.getDeclarablesByType(
                            Binding.class)) {
                amqpAdmin.declareBinding(binding);
            }
        };
    }

    @Bean(name = "outboxTaskScheduler", defaultCandidate = false)
    public ThreadPoolTaskScheduler outboxTaskScheduler() {

        ThreadPoolTaskScheduler scheduler =
                new ThreadPoolTaskScheduler();

        scheduler.setPoolSize(1);

        scheduler.setThreadNamePrefix(
                "tomato-outbox-"
        );

        scheduler.setWaitForTasksToCompleteOnShutdown(true);

        scheduler.setAwaitTerminationSeconds(10);

        return scheduler;
    }
}