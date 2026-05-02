package com.shashi.evalcore.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.Executor;

/**
 * Central bean factory for EvalCore infrastructure components.
 * Separating bean definitions here avoids scattering @Bean across service classes.
 */
@Configuration
public class AppBeans {

    @Value("${logging-dispatch.core-pool-size:2}")
    private int corePoolSize;

    @Value("${logging-dispatch.max-pool-size:5}")
    private int maxPoolSize;

    @Value("${logging-dispatch.queue-capacity:50}")
    private int queueCapacity;

    /**
     * Shared RestTemplate for all outbound HTTP calls.
     * A single instance is safe — it is thread-local at the connection level.
     */
    @Bean
    public RestTemplate sharedRestTemplate() {
        return new RestTemplate();
    }

    /**
     * Dedicated executor for async log dispatch so that log I/O never
     * blocks the main request thread.
     */
    @Bean(name = "logDispatchExecutor")
    public Executor logDispatchExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("log-dispatch-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }
}
