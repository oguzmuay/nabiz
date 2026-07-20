package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.entity.RuleSetVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface RuleSetVersionRepository extends JpaRepository<RuleSetVersion, Long> {

    Optional<RuleSetVersion> findByStatus(RuleSetStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT version FROM RuleSetVersion version WHERE version.status = :status")
    Optional<RuleSetVersion> findByStatusForUpdate(@Param("status") RuleSetStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT version FROM RuleSetVersion version WHERE version.id = :id")
    Optional<RuleSetVersion> findByIdForUpdate(@Param("id") long id);
}
