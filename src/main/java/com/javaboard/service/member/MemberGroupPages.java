package com.javaboard.service.member;

import com.javaboard.dto.member.MemberGroupView;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** The page a group's name links to ({@code fragments/my :: groupName}), from the {@link MemberGroupPage} beans. */
@Component("memberGroupPages")
public class MemberGroupPages {

    private final List<MemberGroupPage> pages;

    public MemberGroupPages(List<MemberGroupPage> pages) {
        this.pages = pages;
    }

    /** The first page a bean names, {@code null} for none. */
    public String path(MemberGroupView group) {
        return pages.stream().map(page -> page.path(group)).flatMap(Optional::stream).findFirst().orElse(null);
    }
}
