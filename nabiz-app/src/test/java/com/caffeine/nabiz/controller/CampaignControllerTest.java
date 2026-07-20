package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.entity.Product;
import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import com.caffeine.nabiz.service.CampaignService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CampaignControllerTest {

    @Test
    void activeReturnsFieldsCalculatedForRestScreen() throws Exception {
        CampaignService campaignService = mock(CampaignService.class);
        Product product = new Product();
        product.setName("Filtre Kahve");
        CampaignDto campaign = new CampaignDto(
                12L,
                product.getName(),
                4,
                "Hafta sonu",
                "Demo kampanya",
                CampaignType.PERCENTAGE_DISCOUNT,
                new BigDecimal("20"),
                new BigDecimal("100"),
                Instant.parse("2026-07-18T00:00:00Z"),
                Instant.parse("2026-07-19T00:00:00Z"));
        when(campaignService.active()).thenReturn(List.of(campaign));

        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new CampaignController(campaignService))
                .build();

        mockMvc.perform(get("/campaigns/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.campaigns[0].id").value(12))
                .andExpect(jsonPath("$.campaigns[0].productName").value("Filtre Kahve"))
                .andExpect(jsonPath("$.campaigns[0].effectivePrice").value(80.00))
                .andExpect(jsonPath("$.campaigns[0].remainingStock").value(4));
    }

    @Test
    void activeReturnsSoldOutCampaignSoTheStorefrontCanShowItsState() throws Exception {
        CampaignService campaignService = mock(CampaignService.class);
        CampaignDto campaign = new CampaignDto(
                15L, "Kulaklık", 0, "Son saatler", "Tükendi",
                CampaignType.FIXED_PRICE, new BigDecimal("500"), new BigDecimal("900"),
                Instant.parse("2026-07-18T00:00:00Z"), Instant.parse("2026-07-22T00:00:00Z"));
        when(campaignService.active()).thenReturn(List.of(campaign));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new CampaignController(campaignService)).build();

        mockMvc.perform(get("/campaigns/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.campaigns[0].id").value(15))
                .andExpect(jsonPath("$.campaigns[0].soldOut").value(true));
    }
}
