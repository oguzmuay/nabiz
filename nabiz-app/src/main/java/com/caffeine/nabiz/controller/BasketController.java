package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.common.MessageResponse;
import com.caffeine.nabiz.model.dto.basket.BasketQuoteDetails;
import com.caffeine.nabiz.service.BasketQuoteService;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.BasketService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.server.ResponseStatusException;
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
    public MessageResponse reserve(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @RequestParam(value = "userId", required = false) Long requestedUserId,
                                   @RequestParam("campaignId") Long campaignId) {
        basketService.reserve(resolveUserId(principal, requestedUserId), campaignId);
        return new MessageResponse("Basket item reserved successfully");
    }

    @PostMapping("/pay")
    public MessageResponse pay(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(value = "userId", required = false) Long requestedUserId) {
        basketService.pay(resolveUserId(principal, requestedUserId));
        return new MessageResponse("Basket payment completed successfully");
    }

    @GetMapping
    public ResponseEntity<BasketQuoteDetails> getBasket(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(value = "userId", required = false) Long requestedUserId) {
        return basketQuoteService
                .findCurrentDetailsForUser(resolveUserId(principal, requestedUserId))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private Long resolveUserId(AppUserPrincipal principal, Long requestedUserId) {
        if (requestedUserId != null && hasAdminRole(principal)) {
            return requestedUserId;
        }
        return requireUserId(principal);
    }

    private boolean hasAdminRole(AppUserPrincipal principal) {
        return principal != null && principal.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private Long requireUserId(AppUserPrincipal principal) {
        if (principal == null || principal.getUserId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kullanıcı kimliği bulunamadı");
        }
        return principal.getUserId();
    }
}
