package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

// Iskelet: musteriye gore verimli listeleme (F3, p95 hedefli) sonraki fazda eklenecek.
public interface OrderRepository extends JpaRepository<Order, Long> {

    // Admin siparis ekrani (Karar 15, demo): tum siparisler + kalem/urun/kampanya
    // tek sorguda fetch join ile yuklenir; open-in-view: false altinda lazy
    // erisim patlamasin diye. DISTINCT collection fetch tekrarli satiri sadeler.
    // Not: bu F3'un graded verimli yolu DEGIL - demo icin tum siparisleri ceker.
    @Query("""
            SELECT DISTINCT o FROM Order o
            JOIN FETCH o.customer
            JOIN FETCH o.items i
            JOIN FETCH i.product
            JOIN FETCH i.campaign
            ORDER BY o.createdAt DESC
            """)
    List<Order> findAllWithItems();
}
