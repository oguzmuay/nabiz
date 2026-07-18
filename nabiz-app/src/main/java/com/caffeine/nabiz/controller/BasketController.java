package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.service.BasketService;
import org.springframework.web.bind.annotation.*;

// Iskelet: request/response gövdesi henuz baglanmadi. Sepet akisinin (Karar 14)
// HTTP yuzeyi; imzalar sonraki adimda DTO + F1 govdesiyle dolacak.
@RestController
@RequestMapping("/baskets")
public class BasketController {

    private final BasketService basketService;

    public BasketController(BasketService basketService) {
        this.basketService = basketService;
    }

    // Secilen kampanyadan 1 adet rezerve eder: kampanya kovasindan atomik stok
    // duser (F1/Karar 6), sepete ACTIVE bir BasketItem ekler. Snapshot YOK (Karar 14).
    @PostMapping("/reserve")
    public void reserve(@RequestParam("customerId") Long customerId,
                        @RequestParam("campaignId") Long campaignId) {
        basketService.reserve(customerId, campaignId);
    }

    // Musterinin sepetindeki ACTIVE kalemleri tek bir Order'a cevirir; her kalem
    // OrderItem'a donusur ve fiyat tam bu anda snapshot'lanir (Karar 14). Tek transaction.
    @PostMapping("/pay")
    public void pay(@RequestParam("customerId") Long customerId) {
        basketService.pay(customerId);
    }

    // Sepet: musterinin ACTIVE kalemlerini canli fiyatla dondurur.
    @GetMapping
    public void getBasket(@RequestParam("customerId") Long customerId) {
        basketService.getBasket(customerId);
    }
}
