package com.javaboard.service.adcheck;

import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.aiuse.AiBoardUse;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** The boards with "AI로 광고 글 찾기" on, for under the privacy policy. */
@Component
class AdCheckBoards implements AiBoardUse {

    private final BoardDirectory boards;
    private final AiChat ai;
    private final AdCheckSettings settings;

    AdCheckBoards(BoardDirectory boards, AiChat ai, AdCheckSettings settings) {
        this.boards = boards;
        this.ai = ai;
        this.settings = settings;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public String name() {
        return "광고 글 찾기";
    }

    @Override
    public Set<Long> boardIds() {
        return !ai.configured(settings.model()) ? Set.of()
                : boards.all().stream().filter(BoardEntry::findsAds).map(BoardEntry::id).collect(Collectors.toUnmodifiableSet());
    }
}
