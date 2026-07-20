package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.AbstractPostgresTest;
import com.caffeine.nabiz.model.entity.Campaign;
import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.entity.Product;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.entity.Stock;
import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CampaignRepositoryPostgresTest extends AbstractPostgresTest {

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findDtoByIdProjectsCampaignProductAndStockFromNativeQuery() {
        Product product = new Product();
        product.setCode("HEADPHONE-1");
        product.setName("Kulaklık");
        product.setCategory(ProductCategory.ELECTRONICS);
        product.setBasePrice(new BigDecimal("1000.0000"));
        product.setCost(new BigDecimal("700.0000"));
        product.setActive(true);
        entityManager.persist(product);

        Instant startsAt = Instant.parse("2026-07-18T12:00:00Z");
        Campaign campaign = new Campaign();
        campaign.setProduct(product);
        campaign.setName("Yaz fırsatı");
        campaign.setDescription("Seçili üründe indirim");
        campaign.setType(CampaignType.PERCENTAGE_DISCOUNT);
        campaign.setDiscountValue(new BigDecimal("20.0000"));
        campaign.setStartsAt(startsAt);
        campaign.setEndsAt(startsAt.plus(2, ChronoUnit.DAYS));
        entityManager.persist(campaign);

        Stock stock = new Stock();
        stock.setCampaign(campaign);
        stock.setRemaining(25);
        entityManager.persistAndFlush(stock);
        entityManager.clear();

        CampaignDto result = campaignRepository.findDtoById(campaign.getId()).orElseThrow();

        assertThat(result.getId()).isEqualTo(campaign.getId());
        assertThat(result.getProductName()).isEqualTo("Kulaklık");
        assertThat(result.getRemainingStock()).isEqualTo(25);
        assertThat(result.getName()).isEqualTo("Yaz fırsatı");
        assertThat(result.getDescription()).isEqualTo("Seçili üründe indirim");
        assertThat(result.getType()).isEqualTo(CampaignType.PERCENTAGE_DISCOUNT);
        assertThat(result.getDiscountValue()).isEqualByComparingTo("20");
        assertThat(result.getBasePrice()).isEqualByComparingTo("1000");
        assertThat(result.getStartsAt()).isEqualTo(startsAt);
        assertThat(result.getEndsAt()).isEqualTo(startsAt.plus(2, ChronoUnit.DAYS));
    }
}
