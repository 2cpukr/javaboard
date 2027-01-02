package com.javaboard.controller.admin.member;

import com.javaboard.dto.member.MemberGroupView;
import com.javaboard.service.member.MemberSearch;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Optional;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.member.MemberLevelChange.Kind;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.service.member.MemberQueryService;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.member.level.MemberLevelUndoService;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@AdminMenu(value = "members", label = "회원 관리", group = "회원", order = 30,
        icon = "M15.75 6a3.75 3.75 0 1 1-7.5 0 3.75 3.75 0 0 1 7.5 0ZM4.501 20.118a7.5 7.5 0 0 1 14.998 0A17.933 17.933 0 0 1 12 21.75c-2.676 0-5.216-.584-7.499-1.632Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MemberPageController {

    private final MemberQueryService service;
    private final MemberLevels levels;
    private final DisplayTime displayTime;
    private final MemberLevelUndoService levelUndo;

    public MemberPageController(MemberQueryService service, MemberLevels levels, DisplayTime displayTime,
                                MemberLevelUndoService levelUndo) {
        this.levelUndo = levelUndo;
        this.displayTime = displayTime;
        this.service = service;
        this.levels = levels;
    }

    /**
     * Lists members newest first, only those at {@code level}, in the member group {@code group} (its id; an unknown
     * one is ignored), in {@code status} (ACTIVE or BLOCKED) and holding
     * {@code q} in the username, nickname or email when given; rows per page come from the {@code admin.page_size}
     * setting. {@code page} is 1-based.
     */
    @GetMapping(value = "/admin/members", produces = MediaType.TEXT_HTML_VALUE)
    public String members(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) Integer level,
                          @RequestParam(required = false) Long group,
                          @RequestParam(required = false) String status, @RequestParam(required = false) String q,
                          @RequestParam(required = false) Long older, @RequestParam(required = false) Long newer,
                          Model model) {
        var allGroups = service.findAllGroups();
        var search = MemberSearch.of(level, allGroups.stream().map(MemberGroupView::id).filter(id -> id.equals(group))
                .findFirst().orElse(null), status, q);
        AdminListPage.show(model, "members", service.findPage(page, search, older, newer));
        model.addAttribute("groups", service.findGroups());
        model.addAttribute("allGroups", allGroups);
        model.addAttribute("levels", levels.all());
        model.addAttribute("level", level);
        model.addAttribute("lastChange", levelUndo.latest(Kind.BULK));
        model.addAttribute("search", search);
        model.addAttribute("today", displayTime.today()); // the block dialog counts its days from here
        model.addAttribute("listUrl", UriComponentsBuilder.fromPath("/admin/members")
                .queryParamIfPresent("q", Optional.ofNullable(search.text()))
                .queryParamIfPresent("status", Optional.ofNullable(search.status()))
                .queryParamIfPresent("level", Optional.ofNullable(level))
                .queryParamIfPresent("group", Optional.ofNullable(search.groupId()))
                .build().toUriString());
        return "admin/members";
    }
}
