package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

// Demo seed (DataInitializer) icin gerekli; giris yapan kullaniciyi bir musteriye baglar.
public interface CustomerRepository extends JpaRepository<Customer, Long> {
}
