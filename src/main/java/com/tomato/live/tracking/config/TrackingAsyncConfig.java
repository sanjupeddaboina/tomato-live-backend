package com.tomato.live.tracking.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration
public class TrackingAsyncConfig {

    @Bean(
            name = "trackingTaskExecutor",
            defaultCandidate = false
    )
    public ThreadPoolTaskExecutor trackingTaskExecutor(
            @Value("${tomato.tracking.worker-count:4}")
            int workerCount,

            @Value("${tomato.tracking.queue-capacity:1000}")
            int queueCapacity
    ) {

        if (workerCount < 1 || workerCount > 32) {

            throw new IllegalArgumentException(
                    "Tracking worker count must be between 1 and 32"
            );
        }

        if (queueCapacity < 1 || queueCapacity > 10000) {

            throw new IllegalArgumentException(
                    "Tracking queue capacity must be between 1 and 10000"
            );
        }

        ThreadPoolTaskExecutor executor =
                new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(workerCount);

        executor.setMaxPoolSize(workerCount);

        executor.setQueueCapacity(queueCapacity);

        executor.setThreadNamePrefix("tomato-tracking-");

        executor.setRejectedExecutionHandler(
                new ThreadPoolExecutor.AbortPolicy()
        );

        executor.setWaitForTasksToCompleteOnShutdown(true);

        executor.setAwaitTerminationSeconds(10);

        return executor;
    }

    @Bean(
            name = "trackingHeartbeatScheduler",
            defaultCandidate = false
    )
    public ThreadPoolTaskScheduler trackingHeartbeatScheduler() {

        ThreadPoolTaskScheduler scheduler =
                new ThreadPoolTaskScheduler();

        scheduler.setPoolSize(1);

        scheduler.setThreadNamePrefix(
                "tomato-tracking-heartbeat-"
        );

        scheduler.setRemoveOnCancelPolicy(true);

        scheduler.setWaitForTasksToCompleteOnShutdown(true);

        scheduler.setAwaitTerminationSeconds(10);

        return scheduler;
    }
}