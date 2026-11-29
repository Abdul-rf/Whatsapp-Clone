package com.whatsapp.repository;

import com.whatsapp.entity.Chat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChatRepository extends JpaRepository<Chat, Long> {

    @Query("""
            SELECT c FROM Chat c
            JOIN c.participants p1
            JOIN c.participants p2
            WHERE c.isGroup = false
              AND p1.user.id = :userId1
              AND p2.user.id = :userId2
            """)
    Optional<Chat> findPrivateChatBetweenUsers(
            @Param("userId1") Long userId1,
            @Param("userId2") Long userId2);

    @Query("""
            SELECT DISTINCT c FROM Chat c
            JOIN c.participants p
            WHERE p.user.id = :userId
            ORDER BY c.updatedAt DESC
            """)
    List<Chat> findAllByUserIdOrderByUpdatedAtDesc(@Param("userId") Long userId);
}
