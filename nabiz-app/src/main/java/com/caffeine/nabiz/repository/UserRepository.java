package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Login akisi kullaniciyi username ile yukler (UserDetailsService). Customer
// baglantisini da kullandigimiz icin ilerde fetch join gerekebilir; simdilik
// LAZY erisim login sonrasi tek seferlik oldugu icin yeterli.
public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);
}
