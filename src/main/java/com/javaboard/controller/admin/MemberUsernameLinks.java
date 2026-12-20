package com.javaboard.controller.admin;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberLookup;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Admin links from the member list to another screen filtered by the member's username ("포인트", "로그인 기록 보기"):
 * the link carries the member id, so the list (which masks usernames) never holds the usernames, and following it
 * redirects to the screen with the username. 404 when there is no such account.
 */
@Component
public class MemberUsernameLinks {

    private final MemberLookup members;

    public MemberUsernameLinks(MemberLookup members) {
        this.members = members;
    }

    /** {@code redirect:path?param=<username of id>}. */
    public String redirect(Long id, String path, String param) {
        var username = members.usernameOf(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        return "redirect:" + UriComponentsBuilder.fromPath(path).queryParam(param, username).encode().build().toUriString();
    }
}
