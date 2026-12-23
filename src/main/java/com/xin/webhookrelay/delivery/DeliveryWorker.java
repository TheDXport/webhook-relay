package com.xin.webhookrelay.delivery;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Wakes up every 2 seconds and delivers whatever is due.
@Component
public class DeliveryWorker {

    private static final int MAX_JOBS_PER_RUN = 20;

    private final DeliveryProcessor processor;

    public DeliveryWorker(DeliveryProcessor processor) {
        this.processor = processor;
    }

    // fixedDelay: wait 2 s AFTER the previous run finishes, so runs never overlap.
    @Scheduled(fixedDelay = 2000)
    public void run() {
        for (int i = 0; i < MAX_JOBS_PER_RUN; i++) {
            boolean didWork = processor.processNextJob();
            if (!didWork) {
                return; // queue is empty, go back to sleep
            }
        }
    }
}