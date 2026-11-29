package com.whatsapp.repository;

import com.whatsapp.entity.Message;
import com.whatsapp.entity.MessageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Page<Message> findByChatIdOrderByCreatedAtDescIdDesc(Long chatId, Pageable pageable);

    Optional<Message> findTopByChatIdOrderByCreatedAtDescIdDesc(Long chatId);

    long countByChatIdAndDeletedFalseAndSenderIdNot(Long chatId, Long senderId);

    long countByChatIdAndDeletedFalseAndSenderIdNotAndCreatedAtAfter(
            Long chatId,
            Long senderId,
            LocalDateTime lastReadAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Message m
            SET m.status = :status
            WHERE m.chat.id = :chatId
              AND m.sender.id <> :readerId
              AND m.status <> :status
            """)
    int updateStatusForOtherSenders(
            @Param("chatId") Long chatId,
            @Param("readerId") Long readerId,
            @Param("status") MessageStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Message m
            SET m.status = com.whatsapp.entity.MessageStatus.DELIVERED
            WHERE m.chat.id = :chatId
              AND m.sender.id <> :recipientId
              AND m.status = com.whatsapp.entity.MessageStatus.SENT
            """)
    int markSentMessagesAsDelivered(
            @Param("chatId") Long chatId,
            @Param("recipientId") Long recipientId);
}
