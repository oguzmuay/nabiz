package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

// Demo seed icin. Gercek katalog/fiyat sorgulari ilerideki fazlarda eklenir.
public interface ProductRepository extends JpaRepository<Product, Long> {
}
