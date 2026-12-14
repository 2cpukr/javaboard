package com.javaboard.controller.admin;

import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.KeyedPage;
import org.springframework.data.domain.Page;
import org.springframework.ui.Model;

import java.util.function.IntFunction;

/** Puts one page of a paged admin list and its page links ({@code nav}) into the model. */
public final class AdminListPage {

    private AdminListPage() {
    }

    /**
     * Loads 1-based {@code page} with {@code finder}. A page past the end (e.g. after rows were deleted or the page
     * size grew) shows the last page instead of an empty table.
     */
    public static <T> Page<T> show(Model model, String name, int page, IntFunction<Page<T>> finder) {
        var result = finder.apply(page);
        if (result.getTotalPages() > 0 && result.getNumber() >= result.getTotalPages()) {
            result = finder.apply(result.getTotalPages());
        }
        model.addAttribute(name, result);
        model.addAttribute("nav", PageNavigation.of(result.getNumber() + 1, result.getTotalPages()));
        return result;
    }

    /**
     * Shows a list read from where the reader left off ({@link KeyedPage}): the page links carry the ids to read the
     * next and previous page from ({@code older}, {@code newer}; {@code admin/pagination}).
     */
    public static <T> void show(Model model, String name, KeyedPage<T> keyed) {
        var result = keyed.page();
        model.addAttribute(name, result);
        model.addAttribute("nav", PageNavigation.of(result.getNumber() + 1, result.getTotalPages()));
        model.addAttribute("pageKeys", keyed);
    }
}
