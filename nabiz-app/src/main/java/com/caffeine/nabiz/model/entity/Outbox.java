package com.caffeine.nabiz.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

// F5 (Karar 8): transactional outbox satiri. Siparis ile ayni transaction'da
// yazilir; ayri bir relay polling ile NATS'e yayinlar. Append-only bir log
// oldugu icin Order ile JPA associationi kurmuyoruz (aggregateId duz kolon);
// outbox siparisin nesne grafina bagli degil, yalnizca ondan turer.
@Entity
@Table(name = "outbox")
@Getter
public class Outbox extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Kararli olay kimligi. Uygulama uretir ve satir yazildiginda sabitlenir:
    // relay ayni satiri tekrar yayinlasa da (at-least-once) event_id degismez,
    // tuketici dedup'i bu deger uzerinden calisir (= Nats-Msg-Id).
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    // Olayin hangi siparise ait oldugu (izlenebilirlik). FK DB'de; burada
    // association degil duz kolon.
    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private Long aggregateId;

    // Yayinlanacak govde. Outbox icerigi yorumlamaz, oldugu gibi tasir.
    @Column(nullable = false, updatable = false)
    private String payload;

    // NULL = henuz yayinlanmadi. Relay yayinladiktan sonra DB saatiyle doldurur.
    @Column(name = "published_at")
    private Instant publishedAt;

    protected Outbox() {
        // JPA icin.
    }

    // eventId disaridan verilir: ayni UUID hem payload icine hem Nats-Msg-Id
    // header'ina yazilir; uc yerin (satir/payload/header) ayni kimligi tasimasi
    // tuketici dedup'inin dogru calismasi icin sart (Karar 8).
    public Outbox(UUID eventId, Long aggregateId, String payload) {
        this.eventId = eventId;
        this.aggregateId = aggregateId;
        this.payload = payload;
    }
}
