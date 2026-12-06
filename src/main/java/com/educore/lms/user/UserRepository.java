package com.educore.lms.user;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.roles r WHERE r.name = :roleName")
    long countByRoleName(@Param("roleName") RoleName roleName);

    java.util.List<User> findTop5ByOrderByCreatedAtDesc();

    @Query("""
            SELECT DISTINCT u FROM User u
            LEFT JOIN u.roles r
            WHERE (:role IS NULL OR r.name = :role)
              AND (:searchPattern IS NULL
                   OR LOWER(u.fullName) LIKE :searchPattern
                   OR LOWER(u.email) LIKE :searchPattern)
            """)
    Page<User> findAllFiltered(
            @Param("role") RoleName role,
            @Param("searchPattern") String searchPattern,
            Pageable pageable
    );

    java.util.List<User> findByEmailEndingWithIgnoreCase(String suffix);
}
