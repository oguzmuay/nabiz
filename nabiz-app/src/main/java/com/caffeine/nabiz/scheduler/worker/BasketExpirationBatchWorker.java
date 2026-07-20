package com.caffeine.nabiz.scheduler.worker;

import com.caffeine.nabiz.config.BasketExpirationProperties;
import com.caffeine.nabiz.repository.BasketItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BasketExpirationBatchWorker {

    private final BasketItemRepository basketItemRepository;
    private final BasketExpirationProperties properties;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int expireBatch() {
        return basketItemRepository.expireIdleBasketItems(
                properties.timeoutSeconds(), properties.batchSize());
        // Normalde expire olan basketItem'lar stock'a iade edildikleri icin burada direkt olarak
        // /campaigns/active endpointin cache'ini kaldirabilirdim. Ancak bu metod 1 dakikada bir calisiyor
        // cache ise 5 saniyede 1 kalkiyor cache'in kendini kaldirmasi ile bu metodun kaldirmasi arasinda
        // gozle gorulebilecek bir fark bulunmuyor.
    }
}
