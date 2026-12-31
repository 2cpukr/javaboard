package com.javaboard.service.board.home;

import java.util.List;

/** Puts icon shortcuts over the sidebar's menu and among what a member may gather in 내 게시판: a bean of the feature they open. */
public interface QuickIconSource {

    /** Its icons, none while the feature is off. Asked on every page, so it must not query. */
    List<QuickIcons.QuickIcon> quickIcons();
}
