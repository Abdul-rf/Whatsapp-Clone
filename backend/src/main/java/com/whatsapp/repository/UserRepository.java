package com.whatsapp.repository;

import com.whatsapp.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);

    List<User> findByPhoneInAndEmailNot(Collection<String> phones, String excludedEmail);

    @Query("""
            SELECT u FROM User u
            WHERE u.email <> :excludedEmail
              AND (LOWER(u.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR u.phone LIKE CONCAT('%', :query, '%'))
            ORDER BY u.name ASC
            """)
    List<User> searchUsers(@Param("query") String query, @Param("excludedEmail") String excludedEmail);
}
