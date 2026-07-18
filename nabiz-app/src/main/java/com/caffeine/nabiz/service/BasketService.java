package com.caffeine.nabiz.service;

import org.springframework.stereotype.Service;

// Iskelet: sepet akisinin cekirdegi (Karar 14). Govdeler sonraki adimda F1/Karar 6
// ile baglanacak:
//   reserve   -> kampanya kovasindan kosullu atomic stok dusumu + ACTIVE BasketItem
//   pay       -> sepetteki ACTIVE kalemler -> tek Order, her kalem -> OrderItem +
//                fiyat snapshot'i (tam odeme aninda), kalemler CONVERTED; tek transaction
//   getBasket -> musterinin ACTIVE kalemleri (canli fiyatla)
@Service
public class BasketService {

    public void reserve(Long customerId, Long campaignId) {
    }

    public void pay(Long customerId) {
    }

    public void getBasket(Long customerId) {
    }
}
