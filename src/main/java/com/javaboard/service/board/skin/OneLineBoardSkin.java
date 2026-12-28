package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.BoardPermissions;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 한줄 게시판: each post is one line of text, written in a box above the list and changed or deleted in its own line
 * (controller/board/OneLineController); posts have no pages of their own. Suggests a text board without replies'
 * extras: attachments, polls, votes, reports, scraps, popular posts and secret posts off.
 */
@Component
@Order(40)
public class OneLineBoardSkin implements BoardSkin {

    public static final String ID = "oneline";
    /** The longest line. */
    public static final int MAX_LENGTH = 100;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "한줄";
    }

    @Override
    public String listFragment() {
        return "board/skins/oneline :: list";
    }

    /** The longest line, for the boxes' {@code maxlength}. */
    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of("lineMax", MAX_LENGTH);
    }

    @Override
    public boolean postPages() {
        return false;
    }

    /** Dropping in to leave a line is a habit like the attendance check, so the board stands beside it. */
    @Override
    public String shortcutIcon() {
        return "board/skins/oneline :: icon";
    }

    @Override
    public String suggestedSettings() {
        return "contentEditor=TEXT secretMode=OFF listScope=ALL pageRows=30 useAttachment=false usePoll=false "
                + "useRecommend=false useDisrecommend=false showVotesInList=false useReport=false useScrap=false "
                + "popularEnabled=false";
    }
}
