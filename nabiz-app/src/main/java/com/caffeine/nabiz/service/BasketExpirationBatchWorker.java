package com.caffeine.nabiz.service;

import com.caffeine.nabiz.config.BasketExpirationProperties;
import com.caffeine.nabiz.repository.BasketItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BasketExpirationBatchWorker {

    private final BasketItemRepository basketItemRepository;
    private final BasketExpirationProperties properties;

    public BasketExpirationBatchWorker(BasketItemRepository basketItemRepository,
                                       BasketExpirationProperties properties) {
        this.basketItemRepository = basketItemRepository;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int expireBatch() {
        return basketItemRepository.expireIdleBasketItems(
                properties.timeoutSeconds(), properties.batchSize());
    }
}
