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
import com.javaboard.service.report.AdPauseSettings;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The AI 광고 글 찾기 screen (menu {@value #MENU}, super administrators only): the boards that are looked at, whether comments and
 * photos are, the day's limit,
 * each AI's prompt, and trying a post's words, which are not kept.
 */
@Service
public class AdCheckAdminService {

    public static final String MENU = "ad-check";
    static final int MAX_TEXT = 20_000;
    static final String NOTHING = "시험할 글의 제목이나 본문을 입력하세요.";
    static final String TOO_LONG = "시험할 글은 " + MAX_TEXT + "자까지 입력하세요.";
    static final String SECRET_TOO_LOW = "비밀글로 바꿀 점수는 신고 관리에 올릴 점수보다 낮을 수 없습니다. 바꾸지 않으려면 0을 입력하세요.";
    private static final String TRIED_BOARD = "자유게시판";

    private final AdCheckSettings settings;
    private final AdCheckPrompts prompts;
    private final AdCheckBudget budget;
    private final AdCheckBacklog backlog;
    private final BoardDirectory boards;
    private final AiChat ai;
    private final AiTryOut tryOut;
    private final SettingChanges changes;
    private final AdPauseSettings pause;

    AdCheckAdminService(AdCheckSettings settings, AdCheckPrompts prompts, AdCheckBudget budget, AdCheckBacklog backlog,
                        BoardDirectory boards, AiChat ai, AiTryOut tryOut, SettingChanges changes, AdPauseSettings pause) {
        this.pause = pause;
        this.backlog = backlog;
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
                settings.model().get(), settings.model().choices(), settings.comments(), settings.photos(), settings.dailyLimit(),
                settings.reportScore(), settings.secretScore(), settings.skipDays(), settings.skipPosts(), pause.view(), budget.usedToday(), backlog.count(),
                ai.configured(settings.model()), prompts.views(ai, settings.model()));
    }

    @Transactional
    public void update(AdCheckSettingsRequest request) {
        if (request.model() != null) {
            changes.saveIfChanged(AdCheckSettings.MODEL_KEY, settings.model().get(), request.model());
        }
        save(AdCheckSettings.COMMENTS_KEY, settings.comments(), request.comments());
        save(AdCheckSettings.PHOTOS_KEY, settings.photos(), request.photos());
        save(AdCheckSettings.LIMIT_KEY, settings.dailyLimit(), request.dailyLimit());
        save(AdCheckSettings.REPORT_KEY, settings.reportScore(), request.reportScore());
        save(AdCheckSettings.SECRET_KEY, settings.secretScore(), request.secretScore());
        // Both are numbers by now. 0 closes nothing.
        int secret = Integer.parseInt(request.secretScore().strip());
        if (secret > 0 && secret < Integer.parseInt(request.reportScore().strip())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "secretScore", SECRET_TOO_LOW);
        }
        // Not sent by a page opened before these were there.
        if (request.skipDays() != null && request.skipPosts() != null) {
            save(AdCheckSettings.SKIP_DAYS_KEY, settings.skipDays(), request.skipDays());
            save(AdCheckSettings.SKIP_POSTS_KEY, settings.skipPosts(), request.skipPosts());
        }
        if (request.pause() != null) {
            update(request.pause());
        }
    }

    private void update(AdCheckSettingsRequest.Pause request) {
        var now = pause.view();
        save(AdPauseSettings.ON_KEY, now.on(), request.on());
        save(AdPauseSettings.FIRST_KEY, now.first(), request.first());
        save(AdPauseSettings.SECOND_KEY, now.second(), request.second());
        save(AdPauseSettings.THIRD_KEY, now.third(), request.third());
        save(AdPauseSettings.DAYS_KEY, now.days(), request.days());
    }

    private void save(String key, int now, String sent) {
        changes.saveIfChanged(key, String.valueOf(now), sent == null ? "" : sent.strip());
    }

    /** {@code sent} is {@code null} from a page opened before there was this choice: it stays as it is. */
    private void save(String key, boolean now, Boolean sent) {
        changes.saveIfChanged(key, String.valueOf(now), String.valueOf(sent == null ? now : sent));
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
        return tryOut.ask(settings.model(), prompts, request.prompts(), post::question, AdVerdict.MAX_ANSWER_TOKENS).stream()
                .map(this::shown).toList();
    }

    /** What would happen to a post of this score. */
    private String what(int score) {
        return settings.closes(score) ? "신고 관리에 올리고 비밀글로 바꿈" : settings.reports(score) ? "신고 관리에 올림" : "그대로 둠";
    }

    private AdCheckTry shown(AiTryOut.Tried tried) {
        if (tried.failure() != null) {
            return new AdCheckTry(tried.by(), null, null, tried.failure());
        }
        return AdVerdict.of(tried.answer()).map(verdict -> new AdCheckTry(tried.by(),
                        verdict.score() + "점, " + what(verdict.score()), verdict.reason(), null))
                .orElseGet(() -> new AdCheckTry(tried.by(), null, null, "정해진 형식으로 답하지 않았습니다."));
    }
}
