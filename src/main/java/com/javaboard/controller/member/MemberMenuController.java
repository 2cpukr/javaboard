package com.javaboard.controller.member;

import com.javaboard.controller.site.SitePage;
import com.javaboard.service.member.MemberBioService;
import com.javaboard.service.member.MemberDisplayNames;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Optional;

/**
 * The member menu's links ({@code fragments/member :: name}, opened by clicking a member's name): they point at a
 * member only by public id, never by username or numeric id, and lead to the pages that already take a nickname
 * (which the page shows anyway): writing them a message, giving them points, blocking them, and their posts on a board, and their profile text for the
 * "프로필 보기" popup (JSON, read only when opened; empty when they show none). An unknown or withdrawn member is not
 * found.
 */
@SitePage
@RequestMapping("/members/{publicId}")
public class MemberMenuController {

    private final MemberDisplayNames names;
    private final MemberBioService bios;

    public MemberMenuController(MemberDisplayNames names, MemberBioService bios) {
        this.names = names;
        this.bios = bios;
    }

    /** The member's profile text for the popup, addresses as links; empty when private or not written. */
    @GetMapping(value = "/profile", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public MemberBioService.BioView profile(@PathVariable String publicId) {
        return bios.byPublicId(publicId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** Writing a message to the member (the message window asks to sign in first), about a post when given: its title. */
    @GetMapping("/message")
    public String message(@PathVariable String publicId, @RequestParam(required = false) String board,
                          @RequestParam(required = false) Long post) {
        return "redirect:" + UriComponentsBuilder.fromPath("/messages/write").queryParam("to", nickname(publicId))
                .queryParamIfPresent("board", Optional.ofNullable(board)).queryParamIfPresent("post", Optional.ofNullable(post)).build().encode().toUriString();
    }

    /** Giving the member points: the gift form, filled in (it asks to sign in first; 404 while gifting is off). */
    @GetMapping("/gift")
    public String gift(@PathVariable String publicId) {
        return "redirect:" + UriComponentsBuilder.fromPath("/my/points/gift")
                .queryParam("to", nickname(publicId)).build().encode().toUriString();
    }

    /** Blocking the member: the block form of 차단 관리 on the member page, filled in (it asks to sign in first). */
    @GetMapping("/block")
    public String block(@PathVariable String publicId) {
        return "redirect:" + UriComponentsBuilder.fromPath("/my/blocks")
                .queryParam("nickname", nickname(publicId)).build().encode().toUriString();
    }

    /** The member's posts on a board: its list searched by author. */
    @GetMapping("/posts")
    public String posts(@PathVariable String publicId, @RequestParam String board) {
        return "redirect:" + UriComponentsBuilder.fromPath("/boards/{code}").queryParam("field", "AUTHOR")
                .queryParam("q", nickname(publicId)).buildAndExpand(board).encode().toUriString();
    }

    private String nickname(String publicId) {
        return names.byPublicId(publicId).map(MemberDisplayNames.Named::nickname)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
