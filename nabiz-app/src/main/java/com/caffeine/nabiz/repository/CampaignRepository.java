package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import com.caffeine.nabiz.model.entity.Campaign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {


    @Query("""
            SELECT new com.caffeine.nabiz.model.dto.campaign.CampaignDto(
                c.id, p.name, s.remaining, c.name, c.description, c.type, c.discountValue,
                p.basePrice, c.startsAt, c.endsAt)
            FROM Campaign c
            JOIN c.product p
            JOIN Stock s ON s.campaign = c
            WHERE c.id = :id
            """)
    Optional<CampaignDto> findDtoById(Long id);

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
