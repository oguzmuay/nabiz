package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Basket;
import org.springframework.data.jpa.repository.JpaRepository;

// Demo seed icin. Rezervasyon/odeme yazma yolu (F1) graded servislerde kalir.
public interface BasketRepository extends JpaRepository<Basket, Long> {
}
