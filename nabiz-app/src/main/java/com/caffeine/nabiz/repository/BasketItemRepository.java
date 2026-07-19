package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.model.dto.BasketItemRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// Sepet ekrani (Karar 15): kullanicinin ACTIVE kalemlerini duz DTO'ya cevirir.
// Salt-okunur; rezervasyon/odeme yazma yolu (F1) graded BasketService'te kalir.
public interface BasketItemRepository extends JpaRepository<BasketItem, Long> {

    @Query("""
            SELECT new com.caffeine.nabiz.model.dto.BasketItemRow(
                bi.id, p.name, c.name, c.type, c.discountValue, p.basePrice, bi.quantity, bi.createdAt)
            FROM BasketItem bi
            JOIN bi.product p
            JOIN bi.campaign c
            JOIN bi.basket b
            WHERE b.user.id = :userId AND bi.status = :status
            ORDER BY bi.createdAt DESC
            """)
    List<BasketItemRow> findItemsByUserAndStatus(Long userId, BasketItemStatus status);

    @Query("""
            SELECT bi
            FROM BasketItem bi
            JOIN FETCH bi.product
            JOIN FETCH bi.campaign
            WHERE bi.basket.id = :basketId AND bi.status = :status
            ORDER BY bi.createdAt, bi.id
            """)
    List<BasketItem> findItemsForPricing(
            @Param("basketId") Long basketId,
            @Param("status") BasketItemStatus status);

    default Integer expireIdleBasketItems(Integer timeoutSeconds, Integer batchSize) {
        if (timeoutSeconds == null || timeoutSeconds <= 0) {
            throw new IllegalArgumentException("p_timeout_seconds must be positive");
        }
        if (batchSize == null || batchSize <= 0) {
            throw new IllegalArgumentException("p_batch_size must be positive");
        }
        return expireIdleBasketItemsNative(timeoutSeconds, batchSize);
    }

    @Query(value = """
            WITH candidates AS (
                SELECT basket_item.id
                FROM basket_item
                WHERE basket_item.status = 'ACTIVE'
                  AND basket_item.created_at <=
                      CURRENT_TIMESTAMP - make_interval(secs => :timeoutSeconds)
                ORDER BY basket_item.created_at, basket_item.id
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            ), expired AS (
                UPDATE basket_item
                SET status = 'EXPIRED'
                FROM candidates
                WHERE basket_item.id = candidates.id
                  AND basket_item.status = 'ACTIVE'
                RETURNING basket_item.basket_id, basket_item.campaign_id, basket_item.quantity
            ), restored_stock AS (
                UPDATE stock
                SET remaining = stock.remaining + expired_by_campaign.quantity
                FROM (
                    SELECT campaign_id, SUM(quantity)::INTEGER AS quantity
                    FROM expired
                    GROUP BY campaign_id
                ) expired_by_campaign
                WHERE stock.campaign_id = expired_by_campaign.campaign_id
                RETURNING stock.campaign_id
            ), advanced_baskets AS (
                UPDATE basket
                SET pricing_revision = basket.pricing_revision + 1
                WHERE basket.id IN (SELECT DISTINCT basket_id FROM expired)
                RETURNING basket.id
            )
            SELECT COUNT(*)::INTEGER
            FROM expired
            """, nativeQuery = true)
    Integer expireIdleBasketItemsNative(@Param("timeoutSeconds") Integer timeoutSeconds,
                                        @Param("batchSize") Integer batchSize);
}
