package com.caffeine.nabiz.service;

import com.caffeine.nabiz.pricing.PricingService;
import com.caffeine.nabiz.pricing.PricingCalculation;
import com.caffeine.nabiz.pricing.PricingCalculator;
import com.caffeine.nabiz.pricing.PricingResult;
import com.caffeine.nabiz.pricing.AppliedAdjustment;
import com.caffeine.nabiz.pricing.AdjustmentScope;
import com.caffeine.nabiz.pricing.BasketQuoteCache;
import com.caffeine.nabiz.pricing.BasketQuoteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BasketService.class, BasketQuoteService.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BasketPricingRollbackPostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private BasketService basketService;

    @MockitoBean
    private PricingService pricingService;

    @MockitoBean
    private BasketQuoteCache basketQuoteCache;

    @Autowired
    private BasketQuoteService basketQuoteService;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate sql;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE basket, stock, campaign, product, app_user CASCADE");
    }

    @Test
    void pricingFailureRollsBackStockBasketAndReservation() {
        long userId = insertUser();
        long productId = insertProduct();
        long campaignId = insertCampaign(productId);
        sql.update("INSERT INTO stock (campaign_id, remaining) VALUES (?, 1)", campaignId);
        when(pricingService.calculateVersioned(any()))
                .thenThrow(new IllegalStateException("simulated pricing failure"));

        assertThatThrownBy(() -> basketService.reserve(userId, campaignId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("simulated pricing failure");

        assertThat(sql.queryForObject(
                "SELECT remaining FROM stock WHERE campaign_id = ?", Integer.class, campaignId)).isEqualTo(1);
        assertThat(sql.queryForObject("SELECT count(*) FROM basket", Integer.class)).isZero();
        assertThat(sql.queryForObject("SELECT count(*) FROM basket_item", Integer.class)).isZero();
    }

    @Test
    void eachReservationAdvancesRevisionAndPersistsAWholeBasketQuote() {
        long userId = insertUser();
        long productId = insertProduct();
        long campaignId = insertCampaign(productId);
        sql.update("INSERT INTO stock (campaign_id, remaining) VALUES (?, 2)", campaignId);
        when(pricingService.calculateVersioned(any())).thenAnswer(invocation -> {
            var context = invocation.getArgument(0, com.caffeine.nabiz.pricing.PricingContext.class);
            return new PricingCalculation(null, new PricingCalculator().calculate(context, java.util.List.of()));
        });

        basketService.reserve(userId, campaignId);
        basketService.reserve(userId, campaignId);

        assertThat(sql.queryForObject("SELECT pricing_revision FROM basket", Long.class)).isEqualTo(2L);
        assertThat(sql.queryForList("""
                SELECT pricing_revision, initial_total, final_total
                FROM basket_quote
                ORDER BY pricing_revision
                """))
                .extracting(
                        row -> ((Number) row.get("pricing_revision")).longValue(),
                        row -> (BigDecimal) row.get("initial_total"),
                        row -> (BigDecimal) row.get("final_total"))
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, new BigDecimal("1000.0000"), new BigDecimal("1000.0000")),
                        org.assertj.core.groups.Tuple.tuple(2L, new BigDecimal("2000.0000"), new BigDecimal("2000.0000")));
    }

    @Test
    void endpointBreakdownSeparatesLineAndBasketAdjustmentsAndPaymentSnapshotsThem() {
        long userId = insertUser();
        long productId = insertProduct();
        long campaignId = insertCampaign(productId);
        sql.update("INSERT INTO stock (campaign_id, remaining) VALUES (?, 1)", campaignId);
        when(pricingService.calculateVersioned(any())).thenAnswer(invocation -> {
            var context = invocation.getArgument(0, com.caffeine.nabiz.pricing.PricingContext.class);
            long lineId = context.lines().getFirst().id();
            LinkedHashMap<Long, BigDecimal> lineTotals = new LinkedHashMap<>();
            lineTotals.put(lineId, new BigDecimal("900"));
            return new PricingCalculation(null, new PricingResult(
                    new BigDecimal("1000"),
                    lineTotals,
                    List.of(
                            new AppliedAdjustment(
                                    "Elektronik yüzde 10", AdjustmentScope.LINE, lineId,
                                    new BigDecimal("-100"), new BigDecimal("900")),
                            new AppliedAdjustment(
                                    "Premium 100 TL", AdjustmentScope.BASKET, null,
                                    new BigDecimal("-100"), new BigDecimal("800"))),
                    new BigDecimal("800")));
        });

        basketService.reserve(userId, campaignId);

        var details = basketQuoteService.findCurrentDetailsForUser(userId).orElseThrow();
        assertThat(details.finalTotal()).isEqualByComparingTo("800");
        assertThat(details.lines()).singleElement().satisfies(line -> {
            assertThat(line.finalTotal()).isEqualByComparingTo("900");
            assertThat(line.adjustments()).singleElement()
                    .extracting(adjustment -> adjustment.ruleName())
                    .isEqualTo("Elektronik yüzde 10");
        });
        assertThat(details.basketAdjustments()).singleElement()
                .extracting(adjustment -> adjustment.ruleName())
                .isEqualTo("Premium 100 TL");

        basketService.pay(userId);

        assertThat(sql.queryForObject("SELECT total_amount FROM \"order\"", BigDecimal.class))
                .isEqualByComparingTo("800");
        assertThat(sql.queryForObject("SELECT unit_price FROM order_item", BigDecimal.class))
                .isEqualByComparingTo("900");
        assertThat(sql.queryForObject("SELECT amount FROM order_adjustment", BigDecimal.class))
                .isEqualByComparingTo("-100");
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM basket_item WHERE status = 'CONVERTED'", Integer.class)).isOne();
    }

    private long insertUser() {
        return sql.queryForObject("""
                INSERT INTO app_user (username, name, email, password_hash, role, enabled)
                VALUES ('pricing-user', 'Pricing User', 'pricing-user@nabiz.test', '!', 'ROLE_USER', true)
                RETURNING id
                """, Long.class);
    }

    private long insertProduct() {
        return sql.queryForObject("""
                INSERT INTO product
                    (code, name, category, base_price, cost, active)
                VALUES ('PRICING-1', 'Pricing Product', 'ELECTRONICS', 1000, 600, true)
                RETURNING id
                """, Long.class);
    }

    private long insertCampaign(long productId) {
        return sql.queryForObject("""
                INSERT INTO campaign
                    (product_id, name, type, discount_value, starts_at, ends_at)
                VALUES (?, 'Pricing Campaign', 'FIXED_PRICE', ?,
                        CURRENT_TIMESTAMP - INTERVAL '1 hour',
                        CURRENT_TIMESTAMP + INTERVAL '1 hour')
                RETURNING id
                """, Long.class, productId, new BigDecimal("1000"));
    }
}
