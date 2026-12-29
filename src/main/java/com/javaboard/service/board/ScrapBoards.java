package com.javaboard.service.board;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardEntry;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Whether the site has scraps (스크랩) for the visitor: the profile card leads to 스크랩 (fragments/member-actions) only
 * while one of the boards in their menu allows them. Answered from {@link BoardDirectory}, without a query of its own.
 * Templates: {@code @scrapBoards.anyIn(siteBoards)}.
 */
@Component("scrapBoards")
public class ScrapBoards {

    private final BoardDirectory directory;

    public ScrapBoards(BoardDirectory directory) {
        this.directory = directory;
    }

    public boolean anyIn(List<BoardMenu> boards) {
        if (boards == null || boards.isEmpty()) {
            return false;
        }
        var allowing = directory.all().stream().filter(BoardEntry::scraps).map(BoardEntry::id).collect(Collectors.toSet());
        return boards.stream().flatMap(group -> group.boards().stream()).anyMatch(board -> allowing.contains(board.id()));
    }
}
