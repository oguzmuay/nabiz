package com.caffeine.nabiz.service;

import com.caffeine.nabiz.AbstractPostgresTest;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(OrderService.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderListingQueryCountPostgresTest extends AbstractPostgresTest {

    @Autowired private OrderService orderService;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private DataSource dataSource;

    private JdbcTemplate sql;
    private Statistics statistics;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE order_item, \"order\", campaign, product, app_user CASCADE");
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        insertCatalogAndCustomer();
    }

    @Test
    void statementCountDoesNotGrowWhenOrderCountDoubles() {
        insertOrder(1L);
        long oneOrderStatements = measuredStatements();

        insertOrder(2L);
        long twoOrderStatements = measuredStatements();

        assertThat(oneOrderStatements).isEqualTo(1);
        assertThat(twoOrderStatements).isEqualTo(oneOrderStatements);
        assertThat(orderService.getCustomerOrders(9001L)).hasSize(2)
                .allSatisfy(order -> assertThat(order.items()).hasSize(1));
    }

    private long measuredStatements() {
        statistics.clear();
        orderService.getCustomerOrders(9001L);
        return statistics.getPrepareStatementCount();
    }

    private void insertCatalogAndCustomer() {
        sql.update("""
                INSERT INTO app_user (id, username, password_hash, role, enabled, name, email)
                VALUES (9001, 'f3-user', 'x', 'ROLE_USER', true, 'F3 User', 'f3@example.invalid')
                """);
        sql.update("""
                INSERT INTO product (id, code, name, category, base_price, cost, active)
                VALUES (9101, 'F3-P', 'F3 Product', 'ELECTRONICS', 100, 70, true)
                """);
        sql.update("""
                INSERT INTO campaign (id, product_id, name, type, discount_value, starts_at, ends_at)
                VALUES (9201, 9101, 'F3 Campaign', 'FIXED_PRICE', 80,
                        CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '1 day')
                """);
    }

    private void insertOrder(long id) {
        sql.update("""
                INSERT INTO \"order\" (id, user_id, status, created_at, total_amount)
                VALUES (?, 9001, 'PAID', CURRENT_TIMESTAMP, 80)
                """, id);
        sql.update("""
                INSERT INTO order_item
                    (id, order_id, product_id, campaign_id, quantity, unit_price, base_price,
                     campaign_price, campaign_name, campaign_type, discount_value)
                VALUES (?, ?, 9101, 9201, 1, 80, 100, 80, 'F3 Campaign', 'FIXED_PRICE', 80)
                """, 9300L + id, id);
    }
}
