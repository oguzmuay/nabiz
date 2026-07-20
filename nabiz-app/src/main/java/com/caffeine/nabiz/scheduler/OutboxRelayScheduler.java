package com.caffeine.nabiz.scheduler;

import com.caffeine.nabiz.config.OutboxProperties;
import com.caffeine.nabiz.scheduler.worker.OutboxRelayWorker;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelayScheduler {

    private final OutboxRelayWorker worker;
    private final OutboxProperties properties;

    public OutboxRelayScheduler(OutboxRelayWorker worker, OutboxProperties properties) {
        this.worker = worker;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${nabiz.outbox.schedule-delay:PT1S}")
    @SchedulerLock(name = "publish-outbox")
    public void publishPending() {
        for (int batch = 0; batch < properties.maxBatchesPerRun(); batch++) {
            int published = worker.publishBatch();
            if (published < properties.batchSize()) {
                break;
            }
        }
    }
}
