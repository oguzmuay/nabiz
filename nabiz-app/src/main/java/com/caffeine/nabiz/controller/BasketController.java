package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.basket.BasketQuoteDetails;
import com.caffeine.nabiz.model.dto.common.MessageResponse;
import com.caffeine.nabiz.service.BasketQuoteService;
import com.caffeine.nabiz.service.BasketService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/basket")
public class BasketController {

    private final BasketService basketService;
    private final BasketQuoteService basketQuoteService;

    public BasketController(BasketService basketService, BasketQuoteService basketQuoteService) {
        this.basketService = basketService;
        this.basketQuoteService = basketQuoteService;
    }

    @PostMapping("/reserve")
    public MessageResponse reserve(@RequestParam("userId") Long userId,
                                   @RequestParam("campaignId") Long campaignId) {
        basketService.reserve(userId, campaignId);
        return new MessageResponse("Basket item reserved successfully");
    }

    @PostMapping("/pay")
    public MessageResponse pay(@RequestParam("userId") Long userId) {
        basketService.pay(userId);
        return new MessageResponse("Basket payment completed successfully");
    }

    @GetMapping
    public ResponseEntity<BasketQuoteDetails> getBasket(@RequestParam("userId") Long userId) {
        return basketQuoteService.findCurrentDetailsForUser(userId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
