package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.dto.CampaignDto;
import com.caffeine.nabiz.model.dto.CampaignRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

// Iskelet: F4 aktif-kampanya (cache'li) sorgusu sonraki fazda eklenecek.
public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    // Demo vitrini (Karar 15): kampanya + urun + kalan stok tek sorguda, duz DTO'ya.
    // Stock ile entity join (ON): kova ayri tablo oldugu icin (Karar 1).
    @Query("""
            SELECT new com.caffeine.nabiz.model.dto.CampaignDto(
                c.id, p.name, s.remaining, c.name, c.description, c.type, c.discountValue,
                p.basePrice, c.startsAt, c.endsAt)
            FROM Campaign c
            JOIN c.product p
            JOIN Stock s ON s.campaign = c
            ORDER BY c.startsAt DESC
            """)
    List<CampaignDto> findAllForDisplay();
}
