package com.javaboard.service.message;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberPublicId;
import com.javaboard.domain.message.MessageBlock;
import com.javaboard.domain.message.MessageBlockId;
import com.javaboard.dto.message.BlockView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.message.MessageBlockRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Member blocks (kept as message blocks): a member blocks another by nickname, and from then on neither may send the
 * other a message ({@link #blockedEitherWay}), and the blocker no longer sees what the other writes ({@link BlockedMembers}).
 * The blocked member is not told; to them the blocker simply cannot receive messages.
 */
@Service
public class MessageBlockService {

    private final MessageBlockRepository blocks;
    private final UserRepository users;
    private final MemberLookup memberLookup;
    private final MemberDisplayNames displayNames;
    private final DisplayTime displayTime;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public MessageBlockService(MessageBlockRepository blocks, UserRepository users, MemberLookup memberLookup,
                               MemberDisplayNames displayNames, DisplayTime displayTime, AuditRecorder auditRecorder,
                               ApplicationEventPublisher events) {
        this.events = events;
        this.blocks = blocks;
        this.users = users;
        this.memberLookup = memberLookup;
        this.displayNames = displayNames;
        this.displayTime = displayTime;
        this.auditRecorder = auditRecorder;
    }

    /** The members {@code userId} blocked, newest first. */
    @Transactional(readOnly = true)
    public List<BlockView> blocked(Long userId) {
        var list = blocks.findByBlocker(userId);
        var authors = displayNames.authors(list.stream().map(block -> block.getId().getBlockedId()).toList());
        return list.stream().map(block -> {
            var author = MemberDisplayNames.Author.of(authors, block.getId().getBlockedId());
            return new BlockView(block.getBlocked().getPublicId(), author.name(), displayTime.formatDate(block.getCreatedAt()));
        }).toList();
    }

    /** Blocks the active member with this nickname; blocking someone already blocked changes nothing. */
    @Transactional
    public void block(Long userId, String nickname) {
        block(userId, nickname, null);
    }

    /**
     * Blocks the active member with this nickname, with the blocker's reason ({@code null} for none; administrators
     * see it); blocking someone already blocked changes nothing.
     */
    @Transactional
    public void block(Long userId, String nickname, String reason) {
        var target = memberLookup.activeByNickname(List.of(nickname)).get(nickname);
        if (target == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", "그 닉네임의 회원을 찾을 수 없습니다.");
        }
        if (target.getId().equals(userId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", "자기 자신은 차단할 수 없습니다.");
        }
        if (blocks.existsById(new MessageBlockId(userId, target.getId()))) {
            return;
        }
        var blocker = users.getReferenceById(userId);
        blocks.save(new MessageBlock(blocker, target, reason));
        auditRecorder.recordMemberAction(AuditAction.MESSAGE_BLOCK, blocker, "blocked=" + target.getId());
        events.publishEvent(new MemberBlocksChangedEvent(userId));
    }

    /** Lifts the block of the member with this public id; lifting one that does not exist changes nothing. */
    @Transactional
    public void unblock(Long userId, String blockedKey) {
        if (!MemberPublicId.wellFormed(blockedKey)) {
            return;
        }
        users.findIdByPublicId(blockedKey).ifPresent(blockedId -> unblock(userId, blockedId));
    }

    private void unblock(Long userId, Long blockedId) {
        var id = new MessageBlockId(userId, blockedId);
        if (blocks.existsById(id)) {
            blocks.deleteById(id);
            auditRecorder.recordMemberAction(AuditAction.MESSAGE_UNBLOCK, users.getReferenceById(userId),
                    "blocked=" + blockedId);
            events.publishEvent(new MemberBlocksChangedEvent(userId));
        }
    }

    /** Those among {@code others} who blocked {@code userId} or whom {@code userId} blocked. */
    @Transactional(readOnly = true)
    public Set<Long> blockedEitherWay(Long userId, Collection<Long> others) {
        return others.isEmpty() ? Set.of() : new HashSet<>(blocks.blockedEitherWay(userId, others));
    }

    /** Whether {@code userId} blocked {@code otherId} (not the other way round). */
    @Transactional(readOnly = true)
    public boolean hasBlocked(Long userId, Long otherId) {
        return blocks.existsById(new MessageBlockId(userId, otherId));
    }
}
