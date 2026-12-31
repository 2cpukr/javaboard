package com.javaboard.service.member;

import com.javaboard.security.SignedInMember;
import org.springframework.stereotype.Component;

import java.util.List;

/** What {@link MyPageMenu} beans add to the menu of 마이페이지 for the signed-in member ({@code fragments/my :: tabs}). */
@Component("myPageMenus")
public class MyPageMenus {

    private final List<MyPageMenu> menus;

    public MyPageMenus(List<MyPageMenu> menus) {
        this.menus = menus;
    }

    public List<MyPageMenu.Item> items() {
        return menus.isEmpty() ? List.of() : SignedInMember.id()
                .map(member -> menus.stream().flatMap(menu -> menu.items(member).stream()).toList()).orElse(List.of());
    }
}
