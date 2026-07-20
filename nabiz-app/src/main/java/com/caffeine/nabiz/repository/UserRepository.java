package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.AppUser;
import com.caffeine.nabiz.model.Segment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

// Kimlik dogrulama ve domain islemleri ayni kullanici kaydini kullanir.
public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);

    Optional<AppUser> findByEmail(String email);

    @Query("SELECT assigned.segment FROM UserAssignedSegment assigned WHERE assigned.user.id = :userId")
    List<Segment> findAssignedSegments(@Param("userId") Long userId);

    @Query("SELECT derived.segment FROM UserSegment derived WHERE derived.user.id = :userId")
    List<Segment> findDerivedSegments(@Param("userId") Long userId);
}
