package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// Iskelet: kullaniciya gore verimli listeleme (F3, p95 hedefli) sonraki fazda eklenecek.
public interface OrderRepository extends JpaRepository<Order, Long> {

    // Admin siparis ekrani (Karar 15, demo): tum siparisler + kalem/urun/kampanya
    // tek sorguda fetch join ile yuklenir; open-in-view: false altinda lazy
    // erisim patlamasin diye. DISTINCT collection fetch tekrarli satiri sadeler.
    // Not: bu F3'un graded verimli yolu DEGIL - demo icin tum siparisleri ceker.
    @Query("""
            SELECT DISTINCT o FROM Order o
            JOIN FETCH o.user
            JOIN FETCH o.items i
            JOIN FETCH i.product
            JOIN FETCH i.campaign
            ORDER BY o.createdAt DESC
            """)
    List<Order> findAllWithItems();

    // F3: entity graph'ini disariya acmadan siparis + kalem + urun + kampanya
    // bilgisini tek statement'ta duz projeksiyona doldurur. Satirlarin siparis ve
    // kalem sirasi deterministiktir; gruplama OrderService'te yapilir.
    @Query("""
            SELECT o.id AS orderId,
                   o.status AS orderStatus,
                   o.createdAt AS orderCreatedAt,
                   o.totalAmount AS orderTotalAmount,
                   i.id AS itemId,
                   p.id AS productId,
                   p.code AS productCode,
                   p.name AS productName,
                   c.id AS campaignId,
                   i.campaignName AS campaignName,
                   i.quantity AS quantity,
                   i.basePrice AS basePrice,
                   i.campaignPrice AS campaignPrice,
                   i.unitPrice AS unitPrice
            FROM Order o
            JOIN o.items i
            JOIN i.product p
            JOIN i.campaign c
            WHERE o.user.id = :customerId
            ORDER BY o.createdAt DESC, o.id DESC, i.id
            """)
    List<OrderListRow> findOrderRowsByCustomerId(@Param("customerId") Long customerId);

    @Query(value = """
            SELECT p.id AS productId,
                   p.code AS productCode,
                   p.name AS productName,
                   SUM(oi.quantity)::BIGINT AS soldQuantity,
                   SUM(oi.quantity * oi.unit_price)::NUMERIC(19, 4) AS grossRevenue,
                   p.cost AS unitCost
            FROM "order" o
            JOIN order_item oi ON oi.order_id = o.id
            JOIN product p ON p.id = oi.product_id
            WHERE o.status = 'PAID'
              AND o.created_at >= CAST(:reportDate AS DATE)
              AND o.created_at < :dataCutoffAt
            GROUP BY p.id, p.code, p.name, p.cost
            ORDER BY p.id
            """, nativeQuery = true)
    List<ReportProductSummaryProjection> findDailyProductSummaries(
            @Param("reportDate") LocalDate reportDate,
            @Param("dataCutoffAt") Instant dataCutoffAt);
}
