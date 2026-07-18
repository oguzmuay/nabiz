package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.Product;
import com.caffeine.nabiz.model.Stock;
import com.caffeine.nabiz.model.dto.CampaignDto;
import com.caffeine.nabiz.model.dto.request.CreateCampaignRequest;
import com.caffeine.nabiz.model.dto.request.UpdateCampaignRequest;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.repository.StockRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private CampaignRepository campaignRepository;
    @Mock private StockRepository stockRepository;

    private CampaignService campaignService;

    @BeforeEach
    void setUp() {
        campaignService = new CampaignService(productRepository, campaignRepository, stockRepository);
    }

    @Test
    void createPersistsCampaignAndInitialStockBucket() {
        Product product = new Product();
        product.setId(42L);
        when(productRepository.findById(42L)).thenReturn(Optional.of(product));
        when(campaignRepository.save(any(Campaign.class))).thenAnswer(invocation -> {
            Campaign campaign = invocation.getArgument(0);
            campaign.setId(7L);
            return campaign;
        });

        Instant startsAt = Instant.parse("2026-07-18T12:00:00Z");
        CreateCampaignRequest request = new CreateCampaignRequest(
                42L,
                " Yaz fırsatı ",
                " Seçili üründe indirim ",
                CampaignType.PERCENTAGE_DISCOUNT,
                new BigDecimal("25"),
                startsAt,
                startsAt.plus(2, ChronoUnit.DAYS),
                120);

        CampaignDto campaign = campaignService.create(request);

        assertThat(campaign.getId()).isEqualTo(7L);
        //assertThat(campaign.getProduct()).isSameAs(product);
        assertThat(campaign.getName()).isEqualTo("Yaz fırsatı");
        assertThat(campaign.getDescription()).isEqualTo("Seçili üründe indirim");

        ArgumentCaptor<Stock> stockCaptor = ArgumentCaptor.forClass(Stock.class);
        verify(stockRepository).save(stockCaptor.capture());
        assertThat(stockCaptor.getValue().getCampaign().getId()).isEqualTo(campaign.getId());
        assertThat(stockCaptor.getValue().getRemaining()).isEqualTo(120);
    }

    @Test
    void createRejectsInvalidTimeWindowBeforeWriting() {
        Instant sameTime = Instant.parse("2026-07-18T12:00:00Z");
        CreateCampaignRequest request = new CreateCampaignRequest(
                42L,
                "Kampanya",
                "Açıklama",
                CampaignType.FIXED_PRICE,
                new BigDecimal("100"),
                sameTime,
                sameTime,
                0);

        assertThatThrownBy(() -> campaignService.create(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bitiş zamanı başlangıç zamanından sonra olmalıdır");

        verifyNoInteractions(productRepository, campaignRepository, stockRepository);
    }

    @Test
    void updateMergesOnlyNonNullFieldsAndPersistsCampaignAndStock() {
        Product product = new Product();
        product.setName("Kulaklık");
        product.setBasePrice(new BigDecimal("1000"));

        Instant startsAt = Instant.parse("2026-07-18T12:00:00Z");
        Campaign campaign = new Campaign();
        campaign.setId(7L);
        campaign.setProduct(product);
        campaign.setName("Eski ad");
        campaign.setDescription("Mevcut açıklama");
        campaign.setType(CampaignType.PERCENTAGE_DISCOUNT);
        campaign.setDiscountValue(new BigDecimal("25"));
        campaign.setStartsAt(startsAt);
        campaign.setEndsAt(startsAt.plus(2, ChronoUnit.DAYS));

        Stock stock = new Stock();
        stock.setCampaign(campaign);
        stock.setRemaining(10);

        when(campaignRepository.findById(7L)).thenReturn(Optional.of(campaign));
        when(stockRepository.findByCampaignId(7L)).thenReturn(Optional.of(stock));
        when(campaignRepository.save(campaign)).thenReturn(campaign);

        UpdateCampaignRequest request = new UpdateCampaignRequest(
                "Yeni ad", null, null, null, null, null, 50);

        CampaignDto result = campaignService.update(7L, request);

        assertThat(campaign.getName()).isEqualTo("Yeni ad");
        assertThat(campaign.getDescription()).isEqualTo("Mevcut açıklama");
        assertThat(campaign.getType()).isEqualTo(CampaignType.PERCENTAGE_DISCOUNT);
        assertThat(campaign.getDiscountValue()).isEqualByComparingTo("25");
        assertThat(campaign.getStartsAt()).isEqualTo(startsAt);
        assertThat(campaign.getEndsAt()).isEqualTo(startsAt.plus(2, ChronoUnit.DAYS));
        assertThat(stock.getRemaining()).isEqualTo(50);
        assertThat(result.getName()).isEqualTo("Yeni ad");
        assertThat(result.getRemainingStock()).isEqualTo(50);
        verify(campaignRepository).save(campaign);
        verify(stockRepository).save(stock);
    }

    @Test
    void updateThrowsWhenCampaignDoesNotExist() {
        when(campaignRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> campaignService.update(99L, new UpdateCampaignRequest()))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Kampanya bulunamadı: 99");

        verifyNoInteractions(stockRepository);
        verify(campaignRepository, never()).save(any());
    }
}
