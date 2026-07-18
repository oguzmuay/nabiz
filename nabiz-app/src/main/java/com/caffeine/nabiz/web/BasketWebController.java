package com.caffeine.nabiz.web;

import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.repository.BasketItemRepository;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.web.dto.BasketItemRow;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

// Sepet ekrani (Karar 15). Giris yapan kullanicinin customerId'si principal'dan
// gelir; admin gibi musteriye bagli olmayan kullanici icin sepet bostur.
@Controller
@RequestMapping("/ui")
public class BasketWebController {

    private final BasketItemRepository basketItemRepository;

    public BasketWebController(BasketItemRepository basketItemRepository) {
        this.basketItemRepository = basketItemRepository;
    }

    @GetMapping("/basket")
    public String basket(@AuthenticationPrincipal AppUserPrincipal principal, Model model) {
        Long customerId = principal.getCustomerId();
        List<BasketItemRow> items = customerId == null
                ? List.of()
                : basketItemRepository.findItemsByCustomerAndStatus(customerId, BasketItemStatus.ACTIVE);
        model.addAttribute("items", items);
        model.addAttribute("hasCustomer", customerId != null);
        return "basket";
    }
}
