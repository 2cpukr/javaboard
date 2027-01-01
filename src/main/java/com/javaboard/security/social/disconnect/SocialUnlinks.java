package com.javaboard.security.social.disconnect;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.service.member.MemberLeavingEvent;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Ends the connections at the SNSs of a member who leaves ({@link SocialUnlink}), through the outbox: a slow or failing
 * SNS never holds the withdrawal, and is asked again later. The link here stays as it is until the member is purged, so
 * the same SNS account cannot sign up anew; a member restored meanwhile agrees at the SNS once more and goes on.
 */
@Component
class SocialUnlinks implements OutboxHandler {

    static final String KIND = "SNS_UNLINK";

    private final List<SocialUnlink> unlinks;
    private final UserOAuthAccountRepository links;
    private final OutboxQueue queue;

    SocialUnlinks(List<SocialUnlink> unlinks, UserOAuthAccountRepository links, OutboxQueue queue) {
        this.unlinks = List.copyOf(unlinks);
        this.links = links;
        this.queue = queue;
    }

    /** In the transaction of the withdrawal. The message has all it takes, as a purge may remove the link first. */
    @EventListener
    void onLeaving(MemberLeavingEvent event) {
        for (var link : links.findAllByUser_IdOrderByConnectedAtAsc(event.userId())) {
            if (link.getDisconnectedAt() == null && unlinks.stream()
                    .anyMatch(each -> each.provider().equals(link.getProvider()) && each.possible(link.getRevokeToken()))) {
                queue.add(KIND, String.join("\n", link.getProvider(), link.getProviderUserId(),
                        link.getRevokeToken() == null ? "" : link.getRevokeToken()));
            }
            link.setRevokeToken(null);
        }
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public void send(String payload) {
        var parts = payload.split("\n", -1);
        // Restored, or signed up anew after a purge, before the SNS could be reached: the connection is theirs again.
        if (links.existsByProviderAndProviderUserIdAndUser_Status(parts[0], parts[1], MemberStatus.ACTIVE)) {
            return;
        }
        var token = parts[2].isEmpty() ? null : parts[2];
        for (var unlink : unlinks) {
            if (unlink.provider().equals(parts[0]) && unlink.possible(token)) {
                unlink.unlink(parts[1], token);
            }
        }
    }

    @Override
    public String advice() {
        return "탈퇴한 회원의 SNS 연결을 끊지 못했습니다. .env의 카카오 어드민 키나 애플 키와 앱 로그를 확인하세요.";
    }
}
