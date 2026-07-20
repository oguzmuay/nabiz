package com.caffeine.nabiz.scheduler;

import com.caffeine.nabiz.config.BasketExpirationProperties;
import com.caffeine.nabiz.scheduler.worker.BasketExpirationBatchWorker;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BasketExpirationScheduler {

    private final BasketExpirationBatchWorker batchWorker;
    private final BasketExpirationProperties properties;

    public BasketExpirationScheduler(BasketExpirationBatchWorker batchWorker,
                                     BasketExpirationProperties properties) {
        this.batchWorker = batchWorker;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${nabiz.basket-expiration.schedule-delay:PT1M}")
    @SchedulerLock(name = "expire-idle-basket-items")
    public void expireIdleBasketItems() {
        for (int batch = 0; batch < properties.maxBatchesPerRun(); batch++) {
            int expiredCount = batchWorker.expireBatch();
            if (expiredCount < properties.batchSize()) {
                break;
            }
        }
    }
}
