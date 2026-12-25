package com.javaboard.repository.message;

import com.javaboard.domain.message.Message;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long>, JpaSpecificationExecutor<Message> {

    @Query("select count(m) from Message m where m.receiver.id = :userId and m.receiverDeleted = false and m.readAt is null")
    long countUnread(Long userId);

    /** Messages a member sent since {@code since} (each receiver counts), for the daily limit. */
    @Query("select count(m) from Message m where m.sender.id = :userId and m.createdAt >= :since")
    long countSentSince(Long userId, Instant since);

    /**
     * The message, locked until the transaction ends: opening it marks it read, and opening it in two tabs or removing
     * it at the same moment must not count it twice in the unread count.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Message m where m.id = :id")
    java.util.Optional<Message> lockById(Long id);

    /**
     * The member's messages among {@code ids}, sent or received (for removing or keeping several at once), locked until
     * the transaction ends and in id order, so both sides removing one at the same moment see each other's change.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Message m where m.id in :ids and (m.receiver.id = :userId or m.sender.id = :userId) order by m.id")
    List<Message> lockOwnedBy(Long userId, Collection<Long> ids);

    /**
     * Messages of a site mailing, by the address prefix of its page ({@code /marketing/<id>/}), as id, receiver, read
     * time, whether the receiver removed it; from the member account that sent it (index {@code idx_messages_sender}).
     */
    @Query("select m.id, m.receiver.id, m.readAt, m.receiverDeleted from Message m where m.sender.id = :senderId "
            + "and m.mailingUrl like :prefix order by m.id")
    List<Object[]> findMailing(Long senderId, String prefix, Limit limit);

    /** Like {@link #findMailing} for a mailing whose sending account was removed. */
    @Query("select m.id, m.receiver.id, m.readAt, m.receiverDeleted from Message m where m.sender is null "
            + "and m.mailingUrl like :prefix order by m.id")
    List<Object[]> findMailingWithoutSender(String prefix, Limit limit);

    /**
     * {@code [id, senderId]} of the newest messages members sent this one and that are in their inbox (not the site's
     * or its mailings), newest first (index {@code idx_messages_receiver}).
     */
    @Query("select m.id, m.sender.id from Message m where m.receiver.id = :userId and m.receiverDeleted = false "
            + "and m.sender is not null and m.mailingUrl is null order by m.id desc")
    List<Object[]> recentSenders(Long userId, Limit limit);

    /** {@code [id, receiverId]} of the newest messages in the member's sent box, newest first (not mailings; index {@code idx_messages_sender}). */
    @Query("select m.id, m.receiver.id from Message m where m.sender.id = :userId and m.senderDeleted = false "
            + "and m.mailingUrl is null order by m.id desc")
    List<Object[]> recentReceivers(Long userId, Limit limit);

    /** How many messages the member keeps past the retention period (received or sent). */
    @Query("select count(m) from Message m where (m.receiver.id = :userId and m.receiverKept = true and m.receiverDeleted = false) "
            + "or (m.sender.id = :userId and m.senderKept = true and m.senderDeleted = false)")
    long countKept(Long userId);

    /**
     * Messages sent before {@code before} that a side still has without keeping it (the retention period,
     * {@code MessageRetention}), oldest first (index {@code idx_messages_created}).
     */
    @Query("select m from Message m where m.createdAt < :before and ((m.receiverDeleted = false and m.receiverKept = false) "
            + "or (m.sender is not null and m.senderDeleted = false and m.senderKept = false)) order by m.createdAt, m.id")
    List<Message> findExpired(Instant before, Limit limit);

    /** Of these photo groups, those a message still has. */
    @Query("select distinct m.photoGroupId from Message m where m.photoGroupId in :groupIds")
    List<Long> photoGroupsAmong(Collection<Long> groupIds);

    @Modifying
    @Query("delete from Message m where m.id in :ids")
    int deleteByIds(Collection<Long> ids);
}
