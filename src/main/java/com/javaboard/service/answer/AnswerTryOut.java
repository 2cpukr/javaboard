package com.javaboard.service.answer;

import com.javaboard.dto.answer.AnswerTry;
import com.javaboard.dto.answer.AnswerTryRequest;
import com.javaboard.dto.answer.AnswerView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiTryOut;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.search.SearchQueries;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Trying "AI 답 보기" on the admin screen: the posts found for a search, how each was found, and the answer of every AI model there is a key for, as a member
 * who may read the board would get them. Counted in the usage statistics, not in anyone's answers of the day.
 */
@Service
public class AnswerTryOut {

    static final String NOTHING = "시험할 검색어를 입력하세요.";
    static final String QUESTIONS = "쓴 사람만 자기 글을 보는 게시판의 글은 AI에게 보내지 않습니다.";
    static final String NOT_FOUND = "찾은 글이 없습니다.";

    private final BoardDirectory boards;
    private final PostLister lister;
    private final SearchQueries searches;
    private final FoundPosts posts;
    private final AnswerPrompts prompts;
    private final AnswerSettings settings;
    private final AiChat ai;
    private final AiTryOut tryOut;

    AnswerTryOut(BoardDirectory boards, PostLister lister, SearchQueries searches, FoundPosts posts, AnswerPrompts prompts,
                 AnswerSettings settings, AiChat ai, AiTryOut tryOut) {
        this.boards = boards;
        this.lister = lister;
        this.searches = searches;
        this.posts = posts;
        this.prompts = prompts;
        this.settings = settings;
        this.ai = ai;
        this.tryOut = tryOut;
    }

    /** Waits for the AIs, so not in a transaction. */
    public AnswerTry ask(AnswerTryRequest request) {
        var checked = searches.board(ArticleSearch.Field.ALL, request.query());
        if (!checked.search().active()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "query", checked.refusal() == null ? NOTHING : checked.refusal());
        }
        var entry = boards.all().stream().filter(one -> one.id().equals(request.boardId())).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "boardId", AnswerAdminService.NO_BOARD));
        if (!AnswerBoards.forAnAi(entry)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "boardId", QUESTIONS);
        }
        var board = boards.withSettings(entry.code()).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "boardId", AnswerAdminService.NO_BOARD));
        var reader = new BoardPermissions(true, false, false, false, false, false, true, false);
        var read = posts.read(board, reader, lister.list(board, reader, 1, checked, null, false, ListChoice.NONE, null), null);
        var found = IntStream.range(0, read.posts().size()).mapToObj(i -> {
            var post = read.posts().get(i);
            return new AnswerTry.Found(i + 1, post.row().title(), PostLinks.post(board.getCode(), post.row().id()),
                    String.join(", ", Stream.of(post.byWords() ? "낱말" : "", post.nearness() != null ? "뜻" : "").filter(how -> !how.isEmpty()).toList()),
                    post.nearness() == null ? null : String.format(Locale.ROOT, "%.2f", post.nearness()));
        }).toList();
        if (found.isEmpty()) {
            return new AnswerTry(found, List.of(), NOT_FOUND);
        }
        if (ai.ready().isEmpty()) {
            return new AnswerTry(found, List.of(), "서버 .env에 AI의 키가 없어서 답은 묻지 않았습니다.");
        }
        return new AnswerTry(found, tryOut.ask(settings.model(), prompts, prompts.saved(), read::question, WrittenAnswer.MAX_ANSWER_TOKENS)
                .stream().map(tried -> shown(tried, found.size())).toList(), null);
    }

    private static AnswerTry.Answer shown(AiTryOut.Tried tried, int posts) {
        if (tried.failure() != null) {
            return new AnswerTry.Answer(tried.by(), List.of(), tried.failure());
        }
        var written = WrittenAnswer.of(tried.answer(), posts);
        return new AnswerTry.Answer(tried.by(), written.sentences().stream().map(one -> new AnswerView.Sentence(one.text(), one.posts())).toList(),
                written.sentences().isEmpty() ? BoardAnswers.NOT_FOUND : null);
    }
}
