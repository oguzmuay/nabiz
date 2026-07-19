package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.BasketItemRow;
import com.caffeine.nabiz.pricing.BasketQuoteDetails;
import com.caffeine.nabiz.pricing.BasketQuoteService;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.BasketService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Iskelet: request/response gövdesi henuz baglanmadi. Sepet akisinin (Karar 14)
// HTTP yuzeyi; imzalar sonraki adimda DTO + F1 govdesiyle dolacak.
@RestController
@RequestMapping("/basket")
public class BasketController {

    private final BasketService basketService;
    private final BasketQuoteService basketQuoteService;

    public BasketController(BasketService basketService, BasketQuoteService basketQuoteService) {
        this.basketService = basketService;
        this.basketQuoteService = basketQuoteService;
    }

    // Secilen kampanyadan 1 adet rezerve eder: kampanya kovasindan atomik stok
    // duser (F1/Karar 6), sepete ACTIVE bir BasketItem ekler. Snapshot YOK (Karar 14).
    @PostMapping("/reserve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reserve(@AuthenticationPrincipal AppUserPrincipal principal,
                        @RequestParam(value = "userId", required = false) Long requestedUserId,
                        @RequestParam("campaignId") Long campaignId) {
        basketService.reserve(resolveUserId(principal, requestedUserId), campaignId);
    }

    // Kullanicinin sepetindeki ACTIVE kalemleri tek bir Order'a cevirir; her kalem
    // OrderItem'a donusur ve fiyat tam bu anda snapshot'lanir (Karar 14). Tek transaction.
    @PostMapping("/pay")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pay(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(value = "userId", required = false) Long requestedUserId) {
        basketService.pay(resolveUserId(principal, requestedUserId));
    }

    // Sepet: kullanicinin ACTIVE kalemlerini canli fiyatla dondurur.
    @GetMapping
    public List<BasketItemRow> getBasket(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(value = "userId", required = false) Long requestedUserId) {
        return basketService.getBasket(resolveUserId(principal, requestedUserId));
    }

    @GetMapping("/quote")
    public ResponseEntity<BasketQuoteDetails> getQuote(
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
