package com.javaboard.service.message;

import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberLookup;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Who a member can write to: ACTIVE accounts (members, and administrators other than the top administrator with a profile
 * nickname) picked by exact nickname, the sender included (a message to oneself, used as a memo, goes through the same
 * checks and counts toward the same limit), and nobody on either side of a block ({@link MessageBlockService}). All of
 * them are refused with the same words, so a member cannot tell whether someone blocked them.
 */
@Component
class MessageReceivers {

    private static final String UNREACHABLE = "쪽지를 받을 수 없는 회원입니다";

    private final MemberLookup memberLookup;
    private final MessageBlockService blocks;

    MessageReceivers(MemberLookup memberLookup, MessageBlockService blocks) {
        this.memberLookup = memberLookup;
        this.blocks = blocks;
    }

    /** Whether either has blocked the other. */
    boolean blocked(Long senderId, Long receiverId) {
        return !blocks.blockedEitherWay(senderId, List.of(receiverId)).isEmpty();
    }

    /** The receivers by nickname, in the order given; refuses the whole list when any of them cannot receive. */
    List<User> reachable(Long senderId, List<String> nicknames) {
        if (nicknames.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "recipients", "받는 사람을 입력하세요.");
        }
        Map<String, User> found = memberLookup.activeByNickname(nicknames);
        var blocked = blocks.blockedEitherWay(senderId, found.values().stream().map(User::getId).toList());
        var refused = nicknames.stream().filter(name -> {
            var user = found.get(name);
            return user == null || blocked.contains(user.getId());
        }).toList();
        if (!refused.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "recipients",
                    UNREACHABLE + ": " + String.join(", ", refused));
        }
        return nicknames.stream().map(found::get).toList();
    }
}
