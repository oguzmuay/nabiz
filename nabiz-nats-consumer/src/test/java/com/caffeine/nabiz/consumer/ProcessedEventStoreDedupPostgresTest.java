package com.caffeine.nabiz.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// F5 / T5.7 (Karar 8): tuketici dedup'inin yuk tasiyan primitifi. Ayni event_id
// iki kez geldiginde ikinci claim false doner; boylece OrderEventListener olayi
// "duplicate" diye atlar. Dogruluk "once SELECT sonra INSERT" ile degil, unique
// PRIMARY KEY + ON CONFLICT DO NOTHING'e yaslanan tek atomik ifadeyle: iki replica
// ayni olayi ayni anda islese bile yalnizca biri true alir. Bunu gercek PostgreSQL'e
// karsi kanitliyoruz; ON CONFLICT davranisi H2'de dogrulanamaz.
@Testcontainers(disabledWithoutDocker = true)
class ProcessedEventStoreDedupPostgresTest {

    // withInitScript tuketicinin kendi schema.sql'ini (nabiz_consumer.processed_events)
    // container acilirken kurar — uretimdeki sql.init ile ayni sema.
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withInitScript("schema.sql");

    private ProcessedEventStore store;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        store = new ProcessedEventStore(new JdbcTemplate(dataSource));
    }

    @Test
    void duplicateEventIsClaimedOnlyOnce() {
        String eventId = UUID.randomUUID().toString();

        assertThat(store.claim(eventId)).isTrue();   // ilk kez: sahiplenildi
        assertThat(store.claim(eventId)).isFalse();  // ayni olay: duplicate, atlanir

        // Farkli bir olay etkilenmez: claim yalnizca ayni kimligi eler.
        assertThat(store.claim(UUID.randomUUID().toString())).isTrue();
    }
}
