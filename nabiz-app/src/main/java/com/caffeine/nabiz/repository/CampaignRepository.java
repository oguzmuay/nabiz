package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Campaign;
import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {


    // Native Query
    @Query(value = """
            SELECT c.id AS "id",
                   p.name AS "productName",
                   s.remaining AS "remainingStock",
                   c.name AS "name",
                   c.description AS "description",
                   c.type AS "type",
                   c.discount_value AS "discountValue",
                   p.base_price AS "basePrice",
                   c.starts_at AS "startsAt",
                   c.ends_at AS "endsAt"
            FROM campaign c
            JOIN product p ON p.id = c.product_id
            LEFT JOIN stock s ON s.campaign_id = c.id
            WHERE c.id = :id
            """, nativeQuery = true)
    Optional<CampaignDto> findDtoById(@Param("id") Long id);

    // JPA Query
    @Query("""
            SELECT new com.caffeine.nabiz.model.dto.campaign.CampaignDto(
                c.id, p.name, s.remaining, c.name, c.description, c.type, c.discountValue,
                p.basePrice, c.startsAt, c.endsAt)
            FROM Campaign c
            JOIN c.product p
            JOIN Stock s ON s.campaign = c
            WHERE c.startsAt <= :now AND c.endsAt >= :now
            ORDER BY c.startsAt DESC, c.id DESC
            """)
    List<CampaignDto> findActiveForDisplay(Instant now);
}
