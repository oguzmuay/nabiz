package com.caffeine.nabiz.service;

import com.caffeine.nabiz.cache.BasketQuoteCache;
import com.caffeine.nabiz.AbstractPostgresTest;
import com.caffeine.nabiz.exception.InsufficientStockException;
import com.caffeine.nabiz.model.dto.pricing.PricingCalculation;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// F1 / T1.4 (Karar 6): odevin acikca istedigi eszamanlilik kaniti. 100 thread ayni
// anda son 10 stoga saldirir. Iddia: kova asla eksiye dusmez, basarili rezervasyon
// sayisi TAM OLARAK baslangic stogu kadar, fazlasi "stok yetersiz" ile temiz
// reddedilir. Dogruluk uygulama kodunda degil StockRepository.decrementIfAvailable'in
// kosullu atomic UPDATE'inde (WHERE remaining >= :q) — iki pod ayni son adede
// saldirsa bile satir kilidiyle serilesir. Gercek PostgreSQL'e karsi kosuyoruz;
// H2 bu davranisi dogrulayamaz. Pricing mock'lu: burada test edilen sey kova.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BasketService.class, BasketQuoteService.class, JacksonAutoConfiguration.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderReservationConcurrencyPostgresTest extends AbstractPostgresTest {

    // Datasource baglantisi base'de (AbstractPostgresTest). Teste ozel tek ek: 100
    // thread ayni anda reserve eder; havuz bu yuku bekleme kuyruguyla karsilamalı ki
    // test baglanti aclik yuzunden degil, gercek stok kovasi yuzunden reddetsin.
    @DynamicPropertySource
    static void poolProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "50");
    }

    @Autowired
    private BasketService basketService;

    @MockitoBean
    private PricingService pricingService;

    @MockitoBean
    private BasketQuoteCache basketQuoteCache;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate sql;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE basket, stock, campaign, product, app_user CASCADE");
        // Basarili reserve'lerin fiyatlandirmasi: kural yok, taban fiyat gecer.
        when(pricingService.calculateVersioned(any())).thenAnswer(invocation -> {
            PricingContext context = invocation.getArgument(0, PricingContext.class);
            return new PricingCalculation(null, new PricingEngine().calculate(context, List.of()));
        });
    }

    @Test
    void concurrentReservationsNeverOversellTheStockBucket() throws Exception {
        int initialStock = 10;
        int attackers = 100;

        long productId = insertProduct();
        long campaignId = insertCampaign(productId);
        sql.update("INSERT INTO stock (campaign_id, remaining) VALUES (?, ?)", campaignId, initialStock);

        long[] userIds = new long[attackers];
        for (int i = 0; i < attackers; i++) {
            userIds[i] = insertUser(i);
        }

        CountDownLatch ready = new CountDownLatch(attackers);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger reserved = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        try (ExecutorService executor = Executors.newFixedThreadPool(attackers)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < attackers; i++) {
                long userId = userIds[i];
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Concurrent reserve start timed out");
                    }
                    try {
                        basketService.reserve(userId, campaignId);
                        reserved.incrementAndGet();
                    } catch (InsufficientStockException expected) {
                        // Kova bitti: temiz red. Bu, fazladan saldiranin dogru sonucu.
                        rejected.incrementAndGet();
                    }
                    return null;
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown(); // Hepsini ayni anda birak.
            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS); // Beklenmeyen istisna varsa test patlar.
            }
        }

        // Kanit: kova tam olarak stok kadar sipariste tukendi, fazlasi reddedildi,
        // kalan sifir (asla eksiye dusmedi — V7 CHECK zaten < 0'i engellerdi).
        assertThat(reserved.get()).isEqualTo(initialStock);
        assertThat(rejected.get()).isEqualTo(attackers - initialStock);
        assertThat(remainingStock(campaignId)).isZero();
    }

    private int remainingStock(long campaignId) {
        return sql.queryForObject(
                "SELECT remaining FROM stock WHERE campaign_id = ?", Integer.class, campaignId);
    }

    private long insertUser(int index) {
        return sql.queryForObject("""
                INSERT INTO app_user (username, name, email, password_hash, role, enabled)
                VALUES (?, 'Attacker', ?, '!', 'ROLE_USER', true)
                RETURNING id
                """, Long.class, "attacker-" + index, "attacker-" + index + "@nabiz.test");
    }

    private long insertProduct() {
        return sql.queryForObject("""
                INSERT INTO product (code, name, category, base_price, cost, active)
                VALUES ('FLASH-1', 'Flash Product', 'ELECTRONICS', 1000, 600, true)
                RETURNING id
                """, Long.class);
    }

    private long insertCampaign(long productId) {
        return sql.queryForObject("""
                INSERT INTO campaign (product_id, name, type, discount_value, starts_at, ends_at)
                VALUES (?, 'Flash Campaign', 'FIXED_PRICE', 1000,
                        CURRENT_TIMESTAMP - INTERVAL '1 hour',
                        CURRENT_TIMESTAMP + INTERVAL '1 hour')
                RETURNING id
                """, Long.class, productId);
    }
}
