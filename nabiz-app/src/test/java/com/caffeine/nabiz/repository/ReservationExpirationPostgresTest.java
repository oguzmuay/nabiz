package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.AppUser;
import com.caffeine.nabiz.model.BaseEntity;
import com.caffeine.nabiz.model.Basket;
import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.Order;
import com.caffeine.nabiz.model.OrderStatus;
import com.caffeine.nabiz.model.Product;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Report;
import com.caffeine.nabiz.model.ReportStatus;
import com.caffeine.nabiz.model.Role;
import jakarta.persistence.Column;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class ReservationExpirationPostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private BasketItemRepository basketItemRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate sql;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
    }

    @Test
    void expiresOnlyIdleActiveItemsUsingDatabaseClockAndMapsOutParameter() {
        Fixture fixture = fixture(100);
        long nineMinutesOld = insertItem(fixture, 1, "ACTIVE", 9);
        long elevenMinutesOld = insertItem(fixture, 2, "ACTIVE", 11);
        long converted = insertItem(fixture, 4, "CONVERTED", 20);

        Integer expiredCount = basketItemRepository.expireIdleBasketItems(600, 500);

        assertThat(expiredCount).isEqualTo(1);
        assertThat(status(nineMinutesOld)).isEqualTo("ACTIVE");
        assertThat(status(elevenMinutesOld)).isEqualTo("EXPIRED");
        assertThat(status(converted)).isEqualTo("CONVERTED");
        assertThat(stock(fixture.campaignId())).isEqualTo(102);
        assertThat(sql.queryForObject(
                "SELECT pricing_revision FROM basket WHERE id = ?",
                Long.class,
                fixture.basketId())).isEqualTo(1L);
    }

    @Test
    void restoresSumOfQuantitiesRatherThanItemCount() {
        Fixture fixture = fixture(40);
        insertItem(fixture, 2, "ACTIVE", 15);
        insertItem(fixture, 5, "ACTIVE", 14);

        Integer expiredCount = basketItemRepository.expireIdleBasketItems(600, 500);

        assertThat(expiredCount).isEqualTo(2);
        assertThat(stock(fixture.campaignId())).isEqualTo(47);
    }

    @Test
    void boundedBatchExpiresTheOldestFiveHundredOfFiveHundredOne() {
        Fixture fixture = fixture(0);
        sql.update("""
                INSERT INTO basket_item
                    (basket_id, product_id, campaign_id, quantity, status, created_at)
                SELECT ?, ?, ?, 1, 'ACTIVE',
                       CURRENT_TIMESTAMP - INTERVAL '2 hours' + g * INTERVAL '1 second'
                FROM generate_series(1, 501) g
                """, fixture.basketId(), fixture.productId(), fixture.campaignId());
        Long newestId = sql.queryForObject(
                "SELECT max(id) FROM basket_item WHERE basket_id = ?", Long.class,
                fixture.basketId());

        Integer expiredCount = basketItemRepository.expireIdleBasketItems(600, 500);

        assertThat(expiredCount).isEqualTo(500);
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM basket_item WHERE status = 'EXPIRED'", Integer.class))
                .isEqualTo(500);
        assertThat(sql.queryForObject(
                "SELECT id FROM basket_item WHERE status = 'ACTIVE'", Long.class))
                .isEqualTo(newestId);
        assertThat(stock(fixture.campaignId())).isEqualTo(500);
    }

    @Test
    void repeatedProcedureCallDoesNotRestoreTheSameReservationTwice() {
        Fixture fixture = fixture(7);
        insertItem(fixture, 3, "ACTIVE", 30);

        assertThat(basketItemRepository.expireIdleBasketItems(600, 500)).isEqualTo(1);
        int stockAfterFirstCall = stock(fixture.campaignId());
        assertThat(basketItemRepository.expireIdleBasketItems(600, 500)).isZero();

        assertThat(stockAfterFirstCall).isEqualTo(10);
        assertThat(stock(fixture.campaignId())).isEqualTo(stockAfterFirstCall);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentProcedureCallsRestoreAReservationOnlyOnce() throws Exception {
        Fixture fixture = fixture(12);
        insertItem(fixture, 3, "ACTIVE", 30);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(() -> callProcedure(ready, start));
            Future<Integer> second = executor.submit(() -> callProcedure(ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(List.of(
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(0, 1);
        }

        assertThat(stock(fixture.campaignId())).isEqualTo(15);
    }

    @Test
    void procedureRejectsNonPositiveInputs() {
        assertThatThrownBy(() -> basketItemRepository.expireIdleBasketItems(0, 500))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("p_timeout_seconds must be positive");
    }

    @Test
    void allBaseEntityTypesReceiveImmutableDatabaseGeneratedCreationTime() throws Exception {
        String suffix = UUID.randomUUID().toString();

        AppUser user = new AppUser();
        user.setUsername("runtime-" + suffix);
        user.setName("Runtime User");
        user.setEmail("runtime-" + suffix + "@nabiz.test");
        user.setPasswordHash("!");
        user.setRole(Role.ROLE_USER);
        user.setEnabled(true);

        Product product = new Product();
        product.setCode("RUNTIME-" + suffix);
        product.setName("Runtime Product");
        product.setCategory(ProductCategory.OTHER);
        product.setBasePrice(new BigDecimal("100.0000"));
        product.setCost(new BigDecimal("60.0000"));
        product.setActive(true);

        Campaign campaign = new Campaign();
        campaign.setProduct(product);
        campaign.setName("Runtime Campaign");
        campaign.setType(CampaignType.FIXED_PRICE);
        campaign.setDiscountValue(new BigDecimal("80.0000"));
        campaign.setStartsAt(Instant.parse("2026-01-01T00:00:00Z"));
        campaign.setEndsAt(Instant.parse("2027-01-01T00:00:00Z"));

        Basket basket = new Basket();
        basket.setUser(user);

        BasketItem basketItem = new BasketItem();
        basketItem.setBasket(basket);
        basketItem.setProduct(product);
        basketItem.setCampaign(campaign);
        basketItem.setQuantity(1);
        basketItem.setStatus(BasketItemStatus.ACTIVE);

        Order order = new Order();
        order.setUser(user);
        order.setStatus(OrderStatus.PAID);
        order.setTotalAmount(BigDecimal.ZERO);

        Report report = new Report();
        report.setReportDate(LocalDate.of(2026, 7, 18));
        report.setStatus(ReportStatus.FAILED);
        report.setCreatedBy("test");
        report.setVersion(1);
        report.setDataCutoffAt(Instant.now());

        assertThat(basket.getCreatedAt()).isNull();
        assertThat(basketItem.getCreatedAt()).isNull();
        assertThat(order.getCreatedAt()).isNull();
        assertThat(report.getCreatedAt()).isNull();

        entityManager.persist(user);
        entityManager.persist(product);
        entityManager.persist(campaign);
        entityManager.persist(basket);
        entityManager.persist(basketItem);
        entityManager.persist(order);
        entityManager.persist(report);
        entityManager.flush();

        assertThat(basket.getCreatedAt()).isNotNull();
        assertThat(basketItem.getCreatedAt()).isNotNull();
        assertThat(order.getCreatedAt()).isNotNull();
        assertThat(report.getCreatedAt()).isNotNull();
        assertThat(Arrays.stream(BaseEntity.class.getMethods())
                .noneMatch(method -> method.getName().equals("setCreatedAt"))).isTrue();

        Field createdAt = BaseEntity.class.getDeclaredField("createdAt");
        assertThat(createdAt.getAnnotation(Column.class).updatable()).isFalse();
        assertThat(sql.queryForList("""
                SELECT table_name
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name IN ('basket', 'basket_item', 'order', 'report')
                  AND column_name = 'created_at'
                  AND column_default IS NOT NULL
                """, String.class)).containsExactlyInAnyOrder(
                "basket", "basket_item", "order", "report");
    }

    private Fixture fixture(int initialStock) {
        String suffix = UUID.randomUUID().toString();
        Long userId = sql.queryForObject("""
                INSERT INTO app_user
                    (username, name, email, password_hash, role, enabled)
                VALUES (?, 'Procedure User', ?, '!', 'ROLE_USER', true)
                RETURNING id
                """, Long.class, "procedure-" + suffix, "procedure-" + suffix + "@nabiz.test");
        Long productId = sql.queryForObject("""
                INSERT INTO product
                    (code, name, category, base_price, cost, active)
                VALUES (?, 'Procedure Product', 'OTHER', 100, 60, true)
                RETURNING id
                """, Long.class, "PROCEDURE-" + suffix);
        Long campaignId = sql.queryForObject("""
                INSERT INTO campaign
                    (product_id, name, type, discount_value, starts_at, ends_at)
                VALUES (?, 'Procedure Campaign', 'FIXED_PRICE', 80,
                        CURRENT_TIMESTAMP - INTERVAL '1 day',
                        CURRENT_TIMESTAMP + INTERVAL '1 day')
                RETURNING id
                """, Long.class, productId);
        sql.update("INSERT INTO stock (campaign_id, remaining) VALUES (?, ?)",
                campaignId, initialStock);
        Long basketId = sql.queryForObject("""
                INSERT INTO basket (user_id) VALUES (?) RETURNING id
                """, Long.class, userId);
        return new Fixture(productId, campaignId, basketId);
    }

    private long insertItem(Fixture fixture, int quantity, String status, int ageMinutes) {
        return sql.queryForObject("""
                INSERT INTO basket_item
                    (basket_id, product_id, campaign_id, quantity, status, created_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP - make_interval(mins => ?))
                RETURNING id
                """, Long.class, fixture.basketId(), fixture.productId(), fixture.campaignId(),
                quantity, status, ageMinutes);
    }

    private String status(long itemId) {
        return sql.queryForObject(
                "SELECT status FROM basket_item WHERE id = ?", String.class, itemId);
    }

    private int stock(long campaignId) {
        return sql.queryForObject(
                "SELECT remaining FROM stock WHERE campaign_id = ?", Integer.class, campaignId);
    }

    private int callProcedure(CountDownLatch ready, CountDownLatch start) throws Exception {
        try (Connection connection = dataSource.getConnection();
             CallableStatement statement = connection.prepareCall(
                     "CALL expire_idle_basket_items(?, ?, ?)")) {
            connection.setAutoCommit(false);
            statement.setInt(1, 600);
            statement.setInt(2, 500);
            statement.registerOutParameter(3, Types.INTEGER);
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent procedure start timed out");
            }
            try {
                statement.execute();
                int result = statement.getInt(3);
                connection.commit();
                return result;
            } catch (Exception exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private record Fixture(long productId, long campaignId, long basketId) {
    }
}
