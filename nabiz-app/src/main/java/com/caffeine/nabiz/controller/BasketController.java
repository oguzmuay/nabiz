package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.BasketItemRow;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.BasketService;
import org.springframework.http.HttpStatus;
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

    public BasketController(BasketService basketService) {
        this.basketService = basketService;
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
    public void pay(@RequestParam("userId") Long userId) {
        basketService.pay(userId);
    }

    // Sepet: kullanicinin ACTIVE kalemlerini canli fiyatla dondurur.
    @GetMapping
    public List<BasketItemRow> getBasket(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(value = "userId", required = false) Long requestedUserId) {
        return basketService.getBasket(resolveUserId(principal, requestedUserId));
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
