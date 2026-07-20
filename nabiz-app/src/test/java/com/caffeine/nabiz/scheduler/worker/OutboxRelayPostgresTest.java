package com.caffeine.nabiz.scheduler.worker;

import com.caffeine.nabiz.AbstractPostgresTest;
import com.caffeine.nabiz.config.NatsProperties;
import com.caffeine.nabiz.config.OutboxProperties;
import com.caffeine.nabiz.repository.OutboxRepository;
import io.nats.client.Connection;
import io.nats.client.Message;
import io.nats.client.Nats;
import io.nats.client.Subscription;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// F5 / T5.6 (Karar 8): outbox relay'inin iki kritik davranisi. Yayin AT-LEAST-ONCE;
// dogruluk "published_at IS NULL" kosuluna yaslanir.
//
// Worker'i elle kuruyoruz cunku iki senaryo iki farkli NATS baglantisi istiyor
// (biri ayakta, biri erisilemez); singleton bean bunu veremezdi. Cagriyi bir
// TransactionTemplate icinde kosuyoruz: @Modifying markPublished aktif transaction
// ister ve bu ayrica uretimin REQUIRES_NEW rollback semantigini taklit eder —
// down senaryosunda flush patlayinca transaction rollback olur.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxRelayPostgresTest extends AbstractPostgresTest {

    // Datasource base'de (AbstractPostgresTest); bu test ayrica gercek bir NATS
    // container'ina ihtiyac duyar. @Testcontainers base'den miras alindigi icin
    // extension bu @Container'i da baslatir.
    @Container
    static final GenericContainer<?> NATS =
            new GenericContainer<>("nats:2.10-alpine").withExposedPorts(4222);

    private static final String SUBJECT = "orders.created";

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private JdbcTemplate sql;
    private TransactionTemplate txTemplate;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        txTemplate = new TransactionTemplate(transactionManager);
        sql.execute("TRUNCATE TABLE outbox, \"order\", app_user CASCADE");
    }

    @Test
    void publishesUnpublishedRowAndMarksItWithStableEventId() throws Exception {
        UUID eventId = UUID.randomUUID();
        String payload = "{\"eventId\":\"" + eventId + "\",\"orderId\":42}";
        long orderId = insertOrder();
        insertOutboxRow(eventId, orderId, payload);

        String natsUrl = "nats://" + NATS.getHost() + ":" + NATS.getMappedPort(4222);
        try (Connection subscriber = Nats.connect(natsUrl);
             Connection publisherConn = Nats.connect(natsUrl)) {
            Subscription subscription = subscriber.subscribe(SUBJECT);
            subscriber.flush(Duration.ofSeconds(5)); // abonelik sunucuda aktif olsun

            OutboxRelayWorker worker = worker(publisherConn, natsUrl);
            int published = txTemplate.execute(status -> worker.publishBatch());
            assertThat(published).isEqualTo(1);

            Message message = subscription.nextMessage(Duration.ofSeconds(5));
            assertThat(message).isNotNull();
            assertThat(message.getHeaders().getFirst("Nats-Msg-Id")).isEqualTo(eventId.toString());
            assertThat(new String(message.getData(), StandardCharsets.UTF_8)).isEqualTo(payload);
        }

        // Yayinlandi: satir DB saatiyle isaretlendi, backlog'tan cikti.
        assertThat(publishedAt(eventId)).isNotNull();
    }

    @Test
    void keepsRowUnpublishedWhenNatsCannotBeReached() throws Exception {
        UUID eventId = UUID.randomUUID();
        long orderId = insertOrder();
        insertOutboxRow(eventId, orderId, "{\"orderId\":" + orderId + "}");

        // "NATS erisilemez" durumunun deterministik temsili: kapali bir baglanti.
        // Reconnect eden canli bir baglantiyla ugrasmak (sonsuz retry -> flush/close
        // blok riski) yerine kapali baglanti kullaniyoruz; publish aninda patlar.
        // Relay acisindan onemli olan sudur: yayin BASARISIZ olursa satir backlog'ta
        // kalir — hata turu (kapali/refused/timeout) davranisi degistirmez.
        String natsUrl = "nats://" + NATS.getHost() + ":" + NATS.getMappedPort(4222);
        Connection closedConnection = Nats.connect(natsUrl);
        closedConnection.close();

        OutboxRelayWorker worker = worker(closedConnection, natsUrl);
        assertThatThrownBy(() -> txTemplate.execute(status -> worker.publishBatch()))
                .isInstanceOf(IllegalStateException.class);

        // Olay KAYBOLMADI: satir hala backlog'ta, NATS donunce sonraki tick yayinlar.
        assertThat(publishedAt(eventId)).isNull();
    }

    private OutboxRelayWorker worker(Connection connection, String url) {
        NatsProperties natsProperties = new NatsProperties(url, SUBJECT);
        OutboxProperties outboxProperties = new OutboxProperties(
                100, 10, Duration.ofSeconds(1), Duration.ofSeconds(2));
        return new OutboxRelayWorker(outboxRepository, connection, natsProperties, outboxProperties);
    }

    private long insertOrder() {
        Long userId = sql.queryForObject("""
                INSERT INTO app_user (username, name, email, password_hash, role, enabled)
                VALUES ('relay-user', 'Relay User', 'relay-user@nabiz.test', '!', 'ROLE_USER', true)
                RETURNING id
                """, Long.class);
        return sql.queryForObject("""
                INSERT INTO "order" (user_id, status, created_at, total_amount)
                VALUES (?, 'PAID', CURRENT_TIMESTAMP, 100.0000)
                RETURNING id
                """, Long.class, userId);
    }

    private void insertOutboxRow(UUID eventId, long orderId, String payload) {
        sql.update("INSERT INTO outbox (event_id, aggregate_id, payload) VALUES (?, ?, ?)",
                eventId, orderId, payload);
    }

    private Object publishedAt(UUID eventId) {
        return sql.queryForMap(
                "SELECT published_at FROM outbox WHERE event_id = ?", eventId).get("published_at");
    }
}
