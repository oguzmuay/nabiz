package com.caffeine.nabiz.service;

import com.caffeine.nabiz.config.NatsProperties;
import com.caffeine.nabiz.config.OutboxProperties;
import com.caffeine.nabiz.model.Outbox;
import com.caffeine.nabiz.repository.OutboxRepository;
import io.nats.client.Connection;
import io.nats.client.impl.Headers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

// F5 (Karar 8): outbox'tan tek batch'i yayinlayan is birimi. Ayri bir REQUIRES_NEW
// transaction: batch'i FOR UPDATE SKIP LOCKED ile kilitler, NATS'e basar, gonderimi
// flush ile teyit eder, sonra DB saatiyle isaretler.
@Service
public class OutboxRelayWorker {


    private static final String EVENT_ID_HEADER = "Nats-Msg-Id";

    private final OutboxRepository outboxRepository;
    private final Connection natsConnection;
    private final NatsProperties natsProperties;
    private final OutboxProperties properties;

    public OutboxRelayWorker(OutboxRepository outboxRepository,
                             Connection natsConnection,
                             NatsProperties natsProperties,
                             OutboxProperties properties) {
        this.outboxRepository = outboxRepository;
        this.natsConnection = natsConnection;
        this.natsProperties = natsProperties;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int publishBatch() {
        List<Outbox> batch = outboxRepository.findUnpublishedBatch(properties.batchSize());
        if (batch.isEmpty()) {
            return 0;
        }

        for (Outbox event : batch) {
            Headers headers = new Headers().add(EVENT_ID_HEADER, event.getEventId().toString());
            natsConnection.publish(natsProperties.subject(), headers,
                    event.getPayload().getBytes(StandardCharsets.UTF_8));
        }

        try {
            natsConnection.flush(properties.publishTimeout());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox flush kesildi", exception);
        } catch (Exception exception) {
            throw new IllegalStateException("Outbox NATS'e yayinlanamadi (flush)", exception);
        }

        for (Outbox event : batch) {
            outboxRepository.markPublished(event.getId());
        }
        return batch.size();
    }
}
