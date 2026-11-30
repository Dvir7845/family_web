package com.familyhome.member;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByRole(Role role);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AppUser u WHERE u.id = :id")
    int deleteUserById(@Param("id") Long id);

    boolean existsByUsername(String username);
}
