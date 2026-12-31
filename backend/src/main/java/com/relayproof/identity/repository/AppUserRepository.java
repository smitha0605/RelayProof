
package com.relayproof.identity.repository;

import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    List<AppUser> findAllByEmailStartingWith(String prefix);

    Page<AppUser> findAllByTeam_IdOrderByCreatedAtDesc(UUID teamId, Pageable pageable);

    List<AppUser> findAllByTeam_IdAndActiveTrueOrderByFullNameAsc(UUID teamId);

    Optional<AppUser> findByIdAndTeam_Id(UUID id, UUID teamId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from AppUser u where u.id = :id and u.team.id = :teamId")
    Optional<AppUser> findByIdAndTeam_IdForUpdate(
            @Param("id") UUID id,
            @Param("teamId") UUID teamId);

    long countByTeam_IdAndRoleAndActiveTrue(UUID teamId, Role role);
}

