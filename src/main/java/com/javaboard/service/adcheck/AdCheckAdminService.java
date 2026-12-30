package com.javaboard.service.adcheck;

import com.javaboard.dto.adcheck.AdCheckAdminView;
import com.javaboard.dto.adcheck.AdCheckSettingsRequest;
import com.javaboard.dto.adcheck.AdCheckTry;
import com.javaboard.dto.adcheck.AdCheckTryRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiTryOut;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The 광고 글 찾기 screen (menu {@value #MENU}, super administrators only): the boards that are looked at, the day's limit,
 * each AI's prompt, and trying a post's words, which are not kept.
 */
@Service
public class AdCheckAdminService {

    public static final String MENU = "ad-check";
    static final int MAX_TEXT = 20_000;
    static final String NOTHING = "시험할 글의 제목이나 본문을 입력하세요.";
    static final String TOO_LONG = "시험할 글은 " + MAX_TEXT + "자까지 입력하세요.";
    private static final String TRIED_BOARD = "자유게시판";

    private final AdCheckSettings settings;
    private final AdCheckPrompts prompts;
    private final AdCheckBudget budget;
    private final BoardDirectory boards;
    private final AiChat ai;
    private final AiTryOut tryOut;
    private final SettingChanges changes;

    AdCheckAdminService(AdCheckSettings settings, AdCheckPrompts prompts, AdCheckBudget budget, BoardDirectory boards,
                        AiChat ai, AiTryOut tryOut, SettingChanges changes) {
        this.settings = settings;
        this.prompts = prompts;
        this.budget = budget;
        this.boards = boards;
        this.ai = ai;
        this.tryOut = tryOut;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public AdCheckAdminView view() {
        return new AdCheckAdminView(boards.all().stream().filter(BoardEntry::findsAds)
                .map(board -> new AdCheckAdminView.Place(board.id(), board.name())).toList(),
                settings.dailyLimit(), budget.usedToday(), ai.configured(), prompts.views(ai));
    }

    @Transactional
    public void update(AdCheckSettingsRequest request) {
        changes.saveIfChanged(AdCheckSettings.LIMIT_KEY, String.valueOf(settings.dailyLimit()),
                request.dailyLimit() == null ? "" : request.dailyLimit().strip());
    }

    @Transactional
    public void updatePrompt(String id, String prompt) {
        prompts.update(changes, id, prompt);
    }

    /** Waits for the AIs, so not in a transaction. */
    public List<AdCheckTry> tryOut(AdCheckTryRequest request) {
        if (request.title().isEmpty() && request.text().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "text", NOTHING);
        }
        if (request.title().length() + request.text().length() > MAX_TEXT) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "text", TOO_LONG);
        }
        var post = new PostToCheck(TRIED_BOARD, request.title(), request.text(), List.of());
        return tryOut.ask(prompts, request.prompts(), post::question, AdVerdict.MAX_ANSWER_TOKENS).stream()
                .map(AdCheckAdminService::shown).toList();
    }

    private static AdCheckTry shown(AiTryOut.Tried tried) {
        if (tried.failure() != null) {
            return new AdCheckTry(tried.ai(), tried.seconds(), null, null, tried.failure());
        }
        return AdVerdict.of(tried.answer()).map(verdict -> new AdCheckTry(tried.ai(), tried.seconds(),
                        verdict.ad() ? "광고로 의심됨" : "광고 아님", verdict.reason(), null))
                .orElseGet(() -> new AdCheckTry(tried.ai(), tried.seconds(), null, null, "정해진 형식으로 답하지 않았습니다."));
    }
}
