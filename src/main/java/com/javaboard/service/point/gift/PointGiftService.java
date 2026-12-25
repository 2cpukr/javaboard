package com.javaboard.service.point.gift;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.message.MessageBlockService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * A member gives some of their points to another member, picked by exact nickname ({@link PointGiftSettings}): the
 * giver pays the gift and its fee (refused when they cannot), the receiver gets the gift at once (no accepting step,
 * new validity from now) and a notification. Not to oneself, a withdrawn member, or anyone on either side of a block,
 * all refused with the same words. A message written with the gift goes as an ordinary message from the giver
 * ({@link MessageService#send}, with its limits, banned words, blocks and cost); when it is refused, so is the gift.
 * The giver needs the gift, the fee and, with a message, the message's cost, checked before anything is written.
 * Gifts one member sends at the same moment wait for one another ({@link MemberWriteGate}), so the limit counts them all.
 * The two members' rows are locked in id order, so two members gifting each other at once never deadlock.
 */
@Service
public class PointGiftService {

    static final String UNREACHABLE = "포인트를 선물할 수 없는 회원입니다.";
    public static final String MESSAGE_TITLE = "포인트 선물";

    private final PointGiftSettings settings;
    private final PointLedger ledger;
    private final PointHistoryRepository histories;
    private final MemberLookup memberLookup;
    private final MemberRecords users;
    private final MemberWriteGate gate;
    private final MemberDisplayNames names;
    private final MessageBlockService blocks;
    private final MessageService messages;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;

    public PointGiftService(PointGiftSettings settings, PointLedger ledger, PointHistoryRepository histories,
                            MemberLookup memberLookup, MemberRecords users, MemberWriteGate gate, MemberDisplayNames names, MessageBlockService blocks,
                            MessageService messages, AuditRecorder auditRecorder, ApplicationEventPublisher events) {
        this.settings = settings;
        this.ledger = ledger;
        this.histories = histories;
        this.memberLookup = memberLookup;
        this.users = users;
        this.gate = gate;
        this.names = names;
        this.blocks = blocks;
        this.messages = messages;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** 404 while gifting is off (or the point system is). */
    public PointGiftSettings.Rules requireOpen() {
        if (!settings.open()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "포인트 선물하기를 사용하지 않습니다.");
        }
        return settings.rules();
    }

    /** How many more gifts the member may send now, or -1 for no limit. */
    @Transactional(readOnly = true)
    public int giftsLeft(Long giverId) {
        var rules = settings.rules();
        if (rules.limitCount() == 0) {
            return -1;
        }
        return (int) Math.max(0, rules.limitCount() - sentSince(giverId, rules));
    }

    @Transactional
    public Result give(Long giverId, String nickname, long points, String message) {
        var rules = requireOpen();
        gate.hold(giverId);
        var giver = users.find(giverId).orElseThrow();
        if (giver.getMemberLevel() == null || giver.getMemberLevel() < rules.minLevel()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "레벨 " + rules.minLevel() + " 이상 회원만 포인트를 선물할 수 있습니다.");
        }
        if (points < rules.min() || points > rules.max()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "points", String.format(
                    "선물할 포인트는 %,d~%,d점 사이로 입력하세요.", rules.min(), rules.max()));
        }
        var receiver = receiver(giverId, nickname);
        if (rules.limitCount() > 0 && sentSince(giverId, rules) >= rules.limitCount()) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,
                    "선물은 " + rules.limitText() + "까지 보낼 수 있습니다. 나중에 다시 보내 주세요.");
        }
        long fee = rules.fee(points);
        boolean withMessage = message != null && !message.isBlank();
        long needed = points + fee + (withMessage ? rules.messageCost() : 0);
        if (giver.getPoints() < needed) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "points", String.format(
                    "포인트가 부족합니다. (필요 %,d점, 보유 %,d점)", needed, giver.getPoints()));
        }
        var giverAuthor = names.authors(List.of(giverId)).get(giverId);
        if (giverAuthor == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "닉네임이 있는 회원만 포인트를 선물할 수 있습니다.");
        }
        var giverName = giverAuthor.name();
        var paid = new PointChange(giverId, PointEntryType.USE, -(points + fee), PointReason.GIFT_SEND,
                String.valueOf(receiver.getId()), null, GiftDescription.sent(nickname, fee), false, true);
        var got = new PointChange(receiver.getId(), PointEntryType.EARN, points, PointReason.GIFT_RECEIVE,
                String.valueOf(giverId), null, GiftDescription.received(giverName), false, false);
        boolean giverFirst = giverId < receiver.getId();
        var first = ledger.apply(giverFirst ? paid : got).orElseThrow();
        var second = ledger.apply(giverFirst ? got : paid).orElseThrow();
        var giverEntry = giverFirst ? first : second;
        var receiverEntry = giverFirst ? second : first;
        if (withMessage) {
            var form = new MessageForm(List.of(nickname), MESSAGE_TITLE);
            form.setContent(message);
            messages.send(giverId, form);
        }
        auditRecorder.recordMemberAction(AuditAction.POINT_GIFT, giver, "points=" + points + ",fee=" + fee);
        events.publishEvent(new PointGiftedEvent(giverId, receiver.getId(), receiverEntry.getId(), points));
        return new Result(nickname, points, fee, giverEntry.getBalanceAfter());
    }

    /** Refuses a nickname the giver cannot give to. */
    @Transactional(readOnly = true)
    public void requireReceiver(Long giverId, String nickname) {
        requireOpen();
        receiver(giverId, nickname);
    }

    private User receiver(Long giverId, String nickname) {
        var receiver = memberLookup.activeByNickname(List.of(nickname)).get(nickname);
        if (receiver == null || receiver.getId().equals(giverId)
                || !blocks.blockedEitherWay(giverId, List.of(receiver.getId())).isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", UNREACHABLE);
        }
        return receiver;
    }

    private long sentSince(Long giverId, PointGiftSettings.Rules rules) {
        return histories.countSince(giverId, PointReason.GIFT_SEND.name(),
                Instant.now().minus(Duration.ofDays(rules.limitDays())));
    }

    /** What was given: to whom, how much, the fee paid on top, and the giver's balance after. */
    public record Result(String nickname, long points, long fee, long balance) {
    }
}
