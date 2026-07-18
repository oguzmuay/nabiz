package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;

// Iskelet: musteriye gore listeleme (F3) gibi sorgular sonraki fazda eklenecek.
public interface OrderRepository extends JpaRepository<Order, Long> {
}
