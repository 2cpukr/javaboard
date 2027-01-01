package com.javaboard.service.answer;

import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.answer.AnswerAdminView;
import com.javaboard.dto.answer.AnswerBoardsRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.settings.ScreenSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The AI 답 보기 screen (menu {@value #MENU}, super administrators only, as it decides what is sent out and paid for): the
 * boards, how far their posts are made ready, and the day's limits. Trying it out is {@link AnswerTryOut}'s.
 */
@Service
public class AnswerAdminService {

    public static final String MENU = "ai-answers";
    static final String PAGE = "/admin/" + MENU;
    static final String NO_BOARD = "그런 게시판이 없습니다. 화면을 다시 여세요.";
    /** What a post is taken to be, for the estimate before any is sent. */
    private static final long TOKENS_A_POST = 500;

    private final AnswerBoards chosen;
    private final AnswerSettings settings;
    private final AnswerPrompts prompts;
    private final AnswerBudget budget;
    private final PostVectors vectors;
    private final PostVectorMaker maker;
    private final AiEmbedding embedding;
    private final AiChat ai;
    private final BoardDirectory boards;
    private final Changes changes;

    /** Where changes are saved and noted. */
    @org.springframework.stereotype.Component
    record Changes(ScreenSettings screens, AuditRecorder audit) {
    }

    AnswerAdminService(AnswerBoards chosen, AnswerSettings settings, AnswerPrompts prompts, AnswerBudget budget, PostVectors vectors, PostVectorMaker maker,
                       AiEmbedding embedding, AiChat ai, BoardDirectory boards, Changes changes) {
        this.chosen = chosen;
        this.settings = settings;
        this.prompts = prompts;
        this.budget = budget;
        this.vectors = vectors;
        this.maker = maker;
        this.embedding = embedding;
        this.ai = ai;
        this.boards = boards;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public AnswerAdminView view() {
        boolean ready = vectors.ready();
        var made = ready ? vectors.made(embedding.model()) : Map.<Long, Long>of();
        var readable = vectors.wanted();
        return new AnswerAdminView(boards.all().stream().filter(this::listed).map(board -> {
            long posts = AnswerBoards.forAnAi(board) ? readable.getOrDefault(board.id(), 0L) : 0;
            return new AnswerAdminView.Place(board.id(), board.name(), chosen.of(board.id()),
                    Math.min(made.getOrDefault(board.id(), 0L), posts), posts, cost(posts)); // Those made secret lately are still stored for a while.
        }).toList(), vectors.version().orElse(null), embedding.model(), embedding.configured(),
                made.values().stream().mapToLong(Long::longValue).sum(), maker.problem(),
                changes.screens().cards(settings), changes.screens().cards(prompts), budget.usedToday(), ai.configured(settings.model()));
    }

    /** One chosen before stays, closed or made a board of questions since, so that it can be turned off. */
    private boolean listed(BoardEntry board) {
        return board.open() && AnswerBoards.forAnAi(board) || chosen.of(board.id()) != ListAnswers.OFF;
    }

    private String cost(long posts) {
        return "$" + embedding.price().multiply(BigDecimal.valueOf(posts * TOKENS_A_POST)).movePointLeft(6).setScale(3, RoundingMode.UP).toPlainString();
    }

    @Transactional
    public void choose(AnswerBoardsRequest request) {
        var known = boards.all().stream().filter(this::listed).map(BoardEntry::id).collect(Collectors.toSet());
        if (!known.containsAll(request.boards().keySet()) || request.boards().containsValue(null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NO_BOARD);
        }
        chosen.choose(request.boards());
    }

    /** Saves the day's limits and what each AI is told. */
    @Transactional
    public void updateSettings(Map<String, String> values) {
        changes.screens().save(PAGE, values);
    }

    /** Throws every vector away; they are made again within minutes, and paid for again. */
    @Transactional
    public void rebuild() {
        if (vectors.ready()) {
            vectors.forgetAll();
            changes.audit().recordAdminAction(AuditAction.AI_ANSWER_REBUILD, null);
        }
    }
}
