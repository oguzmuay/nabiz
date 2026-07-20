package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Stock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

// Kampanya kovasi (hot row). CRUD'un yani sira F1'in cekirdegi burada: kosullu
// atomic stok dusumu (Karar 6).
public interface StockRepository extends JpaRepository<Stock, Long> {

    Optional<Stock> findByCampaignId(Long campaignId);

    // F1/Karar 6: tek round-trip kosullu update. Dogruluk uygulama kodunda degil,
    // "remaining >= :quantity" kosulunda; ayni kovaya eszamanli erisim DB satir
    // kilidiyle serilesir, kova asla eksiye dusmez. Doner deger etkilenen satir
    // sayisi: 0 => kosul tutmadi => stok yetmedi (oku-kontrol-yaz yok, yaris yok).
    // s.campaign.id FK kolonu oldugu icin join olusmaz (Karar 1: kova ayri tabloda).
    @Modifying
    @Query("""
            UPDATE Stock s SET s.remaining = s.remaining - :quantity
            WHERE s.campaign.id = :campaignId AND s.remaining >= :quantity
            """)
    int decrementIfAvailable(Long campaignId, int quantity);
}
