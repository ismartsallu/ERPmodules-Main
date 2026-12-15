package com.erp.api.modules.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);

    @Query("SELECT u FROM AppUser u WHERE u.lockoutEnd IS NULL OR u.lockoutEnd < :now ORDER BY u.fullName")
    List<AppUser> findActiveLookup(@Param("now") Instant now);
}
