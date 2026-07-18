package com.caffeine.nabiz.consumer;

import io.nats.client.Connection;
import io.nats.client.Dispatcher;
import io.nats.client.Message;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * F5'in tuketici tarafi: siparis olaylarini dinler, daha once isledigi bir olay
 * tekrar geldiginde fark edip loglar ve atlar.
 * <p>
 * Yayin tarafi at-least-once'tir (Karar 8) — relay NATS'e bastiktan sonra
 * isaretlemeden once cokerse ayni olay tekrar gelir. Bu yuzden idempotanlik
 * tuketicinin sorumlulugu.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class OrderEventListener {

    /** Olayin kararli kimligini tasiyan header (Karar 8: outbox PK'si). */
    static final String EVENT_ID_HEADER = "Nats-Msg-Id";

    private final Connection connection;
    private final NatsProperties props;
    private final ProcessedEventStore processedEvents;

    @PostConstruct
    public void subscribe() {
        Dispatcher dispatcher = connection.createDispatcher(this::handle);
        dispatcher.subscribe(props.subject(), props.queueGroup());
        log.info("Siparis olaylari dinleniyor: subject={} queueGroup={}",
                props.subject(), props.queueGroup());
    }

    private void handle(Message msg) {
        String eventId = eventIdOf(msg);
        if (eventId == null) {
            // Kimliksiz olay dedup edilemez. Sessizce islemek yerine reddediyoruz:
            // idempotanlik iddiasi ancak her olayin kararli bir kimligi varsa gecerli.
            log.warn("Olayda {} header'i yok, atlaniyor. subject={}",
                    EVENT_ID_HEADER, msg.getSubject());
            return;
        }

        if (!processedEvents.claim(eventId)) {
            log.info("Duplicate olay fark edildi, atlaniyor. eventId={}", eventId);
            return;
        }

        log.info("Olay islendi. eventId={} payload={}",
                eventId, new String(msg.getData(), StandardCharsets.UTF_8));
    }

    private String eventIdOf(Message msg) {
        return msg.getHeaders() == null ? null : msg.getHeaders().getFirst(EVENT_ID_HEADER);
    }

}
