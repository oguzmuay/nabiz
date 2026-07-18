package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.web.dto.BasketItemRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

// Sepet ekrani (Karar 15): musterinin ACTIVE kalemlerini duz DTO'ya cevirir.
// Salt-okunur; rezervasyon/odeme yazma yolu (F1) graded BasketService'te kalir.
public interface BasketItemRepository extends JpaRepository<BasketItem, Long> {

    @Query("""
            SELECT new com.caffeine.nabiz.web.dto.BasketItemRow(
                bi.id, p.name, c.name, c.type, c.discountValue, p.basePrice, bi.quantity, bi.createdAt)
            FROM BasketItem bi
            JOIN bi.product p
            JOIN bi.campaign c
            JOIN bi.basket b
            WHERE b.customer.id = :customerId AND bi.status = :status
            ORDER BY bi.createdAt DESC
            """)
    List<BasketItemRow> findItemsByCustomerAndStatus(Long customerId, BasketItemStatus status);
}
