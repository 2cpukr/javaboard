package com.javaboard.service.member;

import java.util.List;

/**
 * More words in the menu of 마이페이지, between 포인트 and 내 정보: one bean per feature of a site or module. Its pages
 * are the site's own ({@code <main id="content" class="my-page">} with {@code fragments/my :: tabs('<key>')}).
 */
public interface MyPageMenu {

    /**
     * @param key  lower-case letters, digits and {@code -}, e.g. {@code tokens}: what the page gives {@code tabs}
     * @param path the page's address, e.g. {@code /my/tokens}
     * @param name one short word: the menu is one line on the narrowest phone
     */
    record Item(String key, String path, String name) {
    }

    /** The words this member sees, empty for none. Called on every page of 마이페이지, so with a light query at most. */
    List<Item> items(Long memberId);
}
