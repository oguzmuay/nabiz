package com.caffeine.nabiz.service;

import com.caffeine.nabiz.AbstractPostgresTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Manuel F3 kaniti: -Dnabiz.performance=true ile 50k seed uzerinde kosar. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(OrderService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "nabiz.performance", matches = "true")
class OrderListingSeedPerformancePostgresTest extends AbstractPostgresTest {

    @Autowired private OrderService orderService;
    @Autowired private DataSource dataSource;

    @Test
    void seedDatasetP95StaysBelowTwoHundredMilliseconds() throws Exception {
        JdbcTemplate sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE product, app_user CASCADE");
        sql.execute(Files.readString(Path.of("..", "deploy", "seed", "seed.sql")));

        for (int index = 0; index < 20; index++) {
            orderService.getCustomerOrders(100001L);
        }

        long[] samples = new long[200];
        for (int index = 0; index < samples.length; index++) {
            long started = System.nanoTime();
            orderService.getCustomerOrders(100001L);
            samples[index] = System.nanoTime() - started;
        }
        Arrays.sort(samples);
        double p95Millis = samples[189] / 1_000_000.0;
        System.out.printf("F3 seed benchmark: samples=200 p95=%.3fms%n", p95Millis);

        assertThat(p95Millis).isLessThan(200.0);
    }
}
