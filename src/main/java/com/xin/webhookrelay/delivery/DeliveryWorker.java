package com.xin.webhookrelay.delivery;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

import java.time.Duration;

// Runs WORKERS independent loops. Each drains every due job, then sleeps 2 s,
// so one slow target only ties up its own loop.
@Component
public class DeliveryWorker implements SchedulingConfigurer, DisposableBean {

    // Each in-flight delivery holds a DB connection, so keep this under the Hikari pool (default 10).
    private static final int WORKERS = 4;

    private final DeliveryProcessor processor;
    private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

    public DeliveryWorker(DeliveryProcessor processor) {
        this.processor = processor;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        scheduler.setPoolSize(WORKERS);
        scheduler.setThreadNamePrefix("delivery-");
        scheduler.initialize();
        registrar.setScheduler(scheduler);
        for (int i = 0; i < WORKERS; i++) {
            // fixedDelay: a loop waits 2 s after its own run ends; an exception is logged and the next run goes ahead.
            registrar.addFixedDelayTask(this::drain, Duration.ofSeconds(2));
        }
    }

    private void drain() {
        while (processor.processNextJob()) {
            // keep going until nothing is due
        }
    }

    @Override
    public void destroy() {
        scheduler.destroy();
    }
}
