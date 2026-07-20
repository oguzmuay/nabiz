package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.entity.AppUser;
import com.caffeine.nabiz.model.Role;
import com.caffeine.nabiz.model.dto.basket.BasketQuoteDetails;
import com.caffeine.nabiz.service.BasketQuoteService;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.security.SecurityConfig;
import com.caffeine.nabiz.service.BasketService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BasketController.class)
@Import(SecurityConfig.class)
class BasketControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BasketService basketService;

    @MockitoBean
    private BasketQuoteService basketQuoteService;

    @Test
    void userAccountCanReserveForItsOwnUserId() throws Exception {
        mockMvc.perform(post("/basket/reserve")
                        .param("campaignId", "3")
                        .with(user(principal("user", Role.ROLE_USER, 41L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Basket item reserved successfully"));

        verify(basketService).reserve(41L, 3L);
    }

    @Test
    void userAccountCannotOverrideItsOwnId() throws Exception {
        mockMvc.perform(post("/basket/reserve")
                        .param("campaignId", "3")
                        .param("userId", "99")
                        .with(user(principal("user", Role.ROLE_USER, 41L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Basket item reserved successfully"));

        verify(basketService).reserve(41L, 3L);
    }

    @Test
    void adminAccountCanReserveForRequestedUserId() throws Exception {
        mockMvc.perform(post("/basket/reserve")
                        .param("campaignId", "3")
                        .param("userId", "99")
                        .with(user(principal("admin", Role.ROLE_ADMIN, 52L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Basket item reserved successfully"));

        verify(basketService).reserve(99L, 3L);
    }

    @Test
    void adminAccountWithoutRequestedIdUsesItsOwnId() throws Exception {
        mockMvc.perform(post("/basket/reserve")
                        .param("campaignId", "3")
                        .with(user(principal("admin", Role.ROLE_ADMIN, 52L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Basket item reserved successfully"));

        verify(basketService).reserve(52L, 3L);
    }

    @Test
    void principalWithoutRequestedOrOwnIdIsRejected() throws Exception {
        mockMvc.perform(post("/basket/reserve")
                        .param("campaignId", "3")
                        .with(user(principal("admin", Role.ROLE_ADMIN, null)))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(basketService);
    }

    @Test
    void adminAccountCanReadRequestedUsersBasket() throws Exception {
        when(basketQuoteService.findCurrentDetailsForUser(99L)).thenReturn(Optional.of(sampleQuote()));

        mockMvc.perform(get("/basket")
                        .param("userId", "99")
                        .with(user(principal("admin", Role.ROLE_ADMIN, 52L))))
                .andExpect(status().isOk());

        verify(basketQuoteService).findCurrentDetailsForUser(99L);
    }

    @Test
    void userAccountCannotReadAnotherUsersBasket() throws Exception {
        when(basketQuoteService.findCurrentDetailsForUser(41L)).thenReturn(Optional.of(sampleQuote()));

        mockMvc.perform(get("/basket")
                        .param("userId", "99")
                        .with(user(principal("user", Role.ROLE_USER, 41L))))
                .andExpect(status().isOk());

        verify(basketQuoteService).findCurrentDetailsForUser(41L);
    }

    @Test
    void adminAccountWithoutRequestedIdReadsItsOwnBasket() throws Exception {
        when(basketQuoteService.findCurrentDetailsForUser(52L)).thenReturn(Optional.of(sampleQuote()));

        mockMvc.perform(get("/basket")
                        .with(user(principal("admin", Role.ROLE_ADMIN, 52L))))
                .andExpect(status().isOk());

        verify(basketQuoteService).findCurrentDetailsForUser(52L);
    }

    @Test
    void emptyBasketWithoutCurrentQuoteReturnsNoContent() throws Exception {
        when(basketQuoteService.findCurrentDetailsForUser(41L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/basket")
                        .with(user(principal("user", Role.ROLE_USER, 41L))))
                .andExpect(status().isNoContent());

        verify(basketQuoteService).findCurrentDetailsForUser(41L);
    }

    @Test
    void userCanPayForItsOwnBasket() throws Exception {
        mockMvc.perform(post("/basket/pay")
                        .with(user(principal("user", Role.ROLE_USER, 41L)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Basket payment completed successfully"));

        verify(basketService).pay(41L);
    }

    private BasketQuoteDetails sampleQuote() {
        return new BasketQuoteDetails(
                9, 7, 2, 11L,
                new BigDecimal("1000"), new BigDecimal("900"),
                new BigDecimal("-100"), new BigDecimal("800"),
                List.of(), List.of());
    }

    private AppUserPrincipal principal(String username, Role role, Long userId) {
        AppUser appUser = new AppUser();
        appUser.setId(userId);
        appUser.setUsername(username);
        appUser.setPasswordHash("password");
        appUser.setRole(role);
        appUser.setEnabled(true);
        return new AppUserPrincipal(appUser);
    }
}
