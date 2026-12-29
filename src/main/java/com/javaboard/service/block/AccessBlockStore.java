package com.javaboard.service.block;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AccessBlock;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AccessBlockRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Administrators' blocks of one kind in {@code access_blocks} (IP ranges, email domains): a value is stored once per
 * kind ({@code uq_access_block}, 409 on the request field), an end day blocks through that day in the service time
 * zone, every change is audited in the caller's transaction and publishes {@link AccessBlocksChangedEvent} so the
 * cached rules are read again.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AccessBlockStore {

    /**
     * One kind of block: its {@code block_type}, the request field its value comes from, the messages for a missing
     * block and a value already blocked (followed by the value), and its audit actions.
     */
    public record Kind(String type, String field, String notFound, String duplicate,
                       AuditAction created, AuditAction updated, AuditAction deleted) {
    }

    private final AccessBlockRepository blocks;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;

    public AccessBlockStore(AccessBlockRepository blocks, AuditRecorder auditRecorder, DisplayTime displayTime,
                            ApplicationEventPublisher events) {
        this.blocks = blocks;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.events = events;
    }

    /** Every block of the kind, newest first. */
    public List<AccessBlock> list(Kind kind) {
        return blocks.findByBlockTypeOrderByIdDesc(kind.type());
    }

    public boolean exists(Kind kind, String value) {
        return blocks.findByBlockTypeAndBlockValue(kind.type(), value).isPresent();
    }

    public AccessBlock create(Kind kind, String value, String reason, LocalDate expiresOn) {
        requireFree(kind, value, null);
        var block = blocks.saveAndFlush(new AccessBlock(kind.type(), value, reason, displayTime.endOf(expiresOn)));
        auditRecorder.recordAdminAction(kind.created(), String.valueOf(block.getId()));
        events.publishEvent(new AccessBlocksChangedEvent());
        return block;
    }

    /** Adds new blocks of the kind at once (none of them blocked already), recorded as one action. */
    void addAll(Kind kind, List<AccessBlock> added) {
        blocks.saveAllAndFlush(added);
        auditRecorder.recordAdminAction(kind.created(), null, "count=" + added.size());
        events.publishEvent(new AccessBlocksChangedEvent());
    }

    public AccessBlock update(Kind kind, Long id, String value, String reason, LocalDate expiresOn) {
        var block = find(kind, id);
        requireFree(kind, value, id);
        block.change(value, reason, displayTime.endOf(expiresOn));
        blocks.flush();
        auditRecorder.recordAdminAction(kind.updated(), String.valueOf(id));
        events.publishEvent(new AccessBlocksChangedEvent());
        return block;
    }

    public void delete(Kind kind, Long id) {
        blocks.delete(find(kind, id));
        auditRecorder.recordAdminAction(kind.deleted(), String.valueOf(id));
        events.publishEvent(new AccessBlocksChangedEvent());
    }

    /** The last blocked day in the service time zone, {@code null} for no end. */
    public String expiresOn(AccessBlock block) {
        return displayTime.lastDay(block.getExpiresAt());
    }

    public String createdAt(AccessBlock block) {
        return displayTime.format(block.getCreatedAt());
    }

    private AccessBlock find(Kind kind, Long id) {
        return blocks.findByIdAndBlockType(id, kind.type())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, kind.notFound()));
    }

    private void requireFree(Kind kind, String value, Long ownId) {
        blocks.findByBlockTypeAndBlockValue(kind.type(), value)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new BusinessException(HttpStatus.CONFLICT, kind.field(), kind.duplicate() + value);
                });
    }
}
