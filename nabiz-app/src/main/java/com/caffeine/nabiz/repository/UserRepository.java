package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Kimlik dogrulama ve domain islemleri ayni kullanici kaydini kullanir.
public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);

    Optional<AppUser> findByEmail(String email);
}
