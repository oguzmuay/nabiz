package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.model.dto.BasketItemRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.query.Procedure;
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

    @Procedure(procedureName = "expire_idle_basket_items", outputParameterName = "p_expired_count")
    Integer expireIdleBasketItems(@Param("p_timeout_seconds") Integer timeoutSeconds,
                                  @Param("p_batch_size") Integer batchSize);
}
