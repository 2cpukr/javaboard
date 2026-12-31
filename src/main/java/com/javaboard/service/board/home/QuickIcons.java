package com.javaboard.service.board.home;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * The icon shortcuts over the sidebar's menu (fragments/quick-icons), in order: 출석체크, the mini games and 회원순위, each
 * while it is on. Every feature gives its own ({@link QuickIconSource}). A member gathers them with the boards in 내 게시판
 * ({@link com.javaboard.service.board.MyBoards}). Templates: {@code @quickIcons.shown()}.
 */
@Component("quickIcons")
public class QuickIcons {

    private final List<QuickIconSource> sources;

    public QuickIcons(List<QuickIconSource> sources) {
        this.sources = sources;
    }

    /**
     * @param key    letters that stay the same, as kept in 내 게시판 and sent to the app; never a number
     * @param icon   its picture as a fragment expression, such as {@code fragments/quick-icons :: calendar}
     * @param order  its place, smaller first; 출석체크 is 0
     * @param game   whether it is a mini game
     * @param signIn whether it only leads a visitor to the sign-in page
     * @param inApp  whether the app has it too
     */
    public record QuickIcon(String key, String name, String path, String icon, int order, boolean game, boolean signIn, boolean inApp) {
    }

    public List<QuickIcon> shown() {
        return sources.stream().flatMap(source -> source.quickIcons().stream()).sorted(Comparator.comparingInt(QuickIcon::order)).toList();
    }
}
