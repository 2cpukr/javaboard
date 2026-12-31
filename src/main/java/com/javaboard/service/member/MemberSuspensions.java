package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.MemberSuspension;
import com.javaboard.domain.member.User;
import com.javaboard.dto.member.MemberStatusUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.MemberSuspensionRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Blocks a member with the reason and the last blocked day (service time zone) an administrator gave, and lifts the
 * block, which deletes both. The caller locks the member's row, audits the change and never writes the reason to the
 * audit log. Blocks run out through {@link MemberSuspensionEnd}.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class MemberSuspensions {

    private final MemberSuspensionRepository suspensions;
    private final DisplayTime displayTime;

    public MemberSuspensions(MemberSuspensionRepository suspensions, DisplayTime displayTime) {
        this.suspensions = suspensions;
        this.displayTime = displayTime;
    }

    /** Blocks the member, or changes the reason and end of a member already blocked. */
    public void block(User member, MemberStatusUpdateRequest request) {
        if (request.reason() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "reason", "차단하는 이유를 입력하세요.");
        }
        // The end is always chosen: a block without one is asked for (noEnd), never what is left out.
        if (request.noEnd() == (request.expiresOn() != null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "expiresOn", "차단 기간을 고르세요.");
        }
        var end = displayTime.endOf(request.expiresOn());
        if (end != null && !end.isAfter(Instant.now())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "expiresOn", "막는 마지막 날은 오늘이나 그 뒤로 고르세요.");
        }
        member.setStatus(MemberStatus.BLOCKED);
        suspensions.findById(member.getId()).ifPresentOrElse(kept -> kept.change(request.reason(), end),
                () -> suspensions.save(new MemberSuspension(member.getId(), request.reason(), end)));
    }

    /** Makes the member active again and forgets the reason and end. */
    public void lift(User member) {
        member.setStatus(MemberStatus.ACTIVE);
        forget(member.getId());
    }

    /** Deletes the reason and end of a member who is no longer blocked but withdrawn. */
    public void forget(Long memberId) {
        suspensions.findById(memberId).ifPresent(suspensions::delete);
    }

    /** The reasons and ends of the blocked ones among these members, by member id, in one query (none for no blocked). */
    Map<Long, MemberSuspension> of(Collection<User> members) {
        var blocked = members.stream().filter(member -> member.getStatus() == MemberStatus.BLOCKED).map(User::getId).toList();
        return blocked.isEmpty() ? Map.of() : suspensions.findAllById(blocked).stream()
                .collect(Collectors.toMap(MemberSuspension::getUserId, Function.identity()));
    }
}
