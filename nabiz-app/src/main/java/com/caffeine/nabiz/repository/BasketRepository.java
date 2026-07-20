package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Basket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Kullanici basina tek sepet (Karar 14c). Tekilligi user_id UNIQUE garanti eder.
public interface BasketRepository extends JpaRepository<Basket, Long> {

    Optional<Basket> findByUserId(Long userId);
}
