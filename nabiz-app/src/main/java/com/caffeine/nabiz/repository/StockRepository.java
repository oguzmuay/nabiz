package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Stock;
import org.springframework.data.jpa.repository.JpaRepository;

// Demo seed icin kampanya kovasini olusturur. F1'in atomik kosullu update'i
// (Karar 6) burada DEGIL; bu yalnizca JpaRepository CRUD'u.
public interface StockRepository extends JpaRepository<Stock, Long> {
}
