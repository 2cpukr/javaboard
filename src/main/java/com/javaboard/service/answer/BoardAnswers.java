package com.javaboard.service.answer;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.answer.AnswerOffer;
import com.javaboard.dto.answer.AnswerView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.admin.AdministratorKeys;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.post.PostLister;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * "AI 답 보기" over a board's searched list (user decision 2026-12-30): the site finds the posts, by the search's words and by
 * what they mean, under the list's own conditions ({@link FoundPosts}), and an AI only reads them and answers in a few
 * sentences that name the posts they come from. Offered where {@link AnswerBoards} says so, to members or first to administrators only. The same question about the same posts is
 * answered once for a while. Waits for the AI: call {@link #answer} outside a transaction.
 */
@Service
public class BoardAnswers {

    static final String LATER = "지금은 답을 만들지 못했습니다. 잠시 뒤 다시 눌러 주세요.";
    static final String NOT_FOUND = "찾은 글에서 답이 될 내용을 찾지 못했습니다.";
    static final String NONE_LEFT = "오늘 볼 수 있는 답을 모두 보았습니다. 내일 다시 눌러 주세요.";
    static final String USED_UP = "오늘은 사이트에서 준비한 AI 답이 모두 나갔습니다. 내일 다시 눌러 주세요.";
    private static final Duration KEPT = Duration.ofMinutes(10);

    /** Says why there is no answer, to everyone who waits for it. */
    private static final class NoAnswer extends RuntimeException {
        NoAnswer(String reason) {
            super(reason);
        }
    }

    private final AnswerBoards boards;
    private final FoundPosts posts;
    private final AnswerBudget budget;
    private final AnswerPrompts prompts;
    private final AnswerSettings settings;
    private final AiChat ai;
    private final AdministratorKeys administrators;
    private final BoardSkins skins;
    /** By all the AI was sent, which is what the answer depends on: whoever is shown one may read every post in it. */
    private final RecentCache<String, WrittenAnswer> kept = new RecentCache<>(200, KEPT);
    private final SharedReads<String> asking = new SharedReads<>(Duration.ofSeconds(100));

    BoardAnswers(AnswerBoards boards, FoundPosts posts, AnswerBudget budget, AnswerPrompts prompts, AnswerSettings settings, AiChat ai,
                 AdministratorKeys administrators, BoardSkins skins) {
        this.boards = boards;
        this.posts = posts;
        this.budget = budget;
        this.prompts = prompts;
        this.settings = settings;
        this.ai = ai;
        this.administrators = administrators;
        this.skins = skins;
    }

    /** The button over this list for this member; none over a list that is no search, looked for an author, or
     *  found nothing where only words are looked for. */
    public Optional<AnswerOffer> offer(Board board, BoardPermissions permissions, PostLister.Listed listed, Long memberId) {
        var list = listed.list();
        if (!list.search().active() || list.search().field() == ArticleSearch.Field.AUTHOR
                || !offers(board, permissions, memberId) || (list.rows().isEmpty() && !posts.beyondWords(board))) {
            return Optional.empty();
        }
        var notes = skins.of(board.getSkin()).answerNotes();
        return Optional.of(new AnswerOffer(notes.about(), notes.warning(), budget.left(memberId)));
    }

    private boolean offers(Board board, BoardPermissions permissions, Long memberId) {
        var to = boards.of(board.getId());
        // Questions only their writer and the managers see are nothing to read to an AI.
        return to != ListAnswers.OFF && memberId != null && permissions.read() && board.getListScope() == ListScope.ALL
                && ai.configured(settings.model()) && (to == ListAnswers.MEMBERS || administrators.isAdministrator(memberId));
    }

    /** @throws BusinessException 404 where the button is not offered */
    public AnswerView answer(Board board, BoardPermissions permissions, PostLister.Listed listed, Long memberId) {
        if (offer(board, permissions, listed, memberId).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이 목록에서는 AI 답을 볼 수 없습니다.");
        }
        var read = posts.read(board, permissions, listed, memberId);
        if (read.posts().isEmpty()) {
            return AnswerView.none(NOT_FOUND, budget.left(memberId));
        }
        try {
            var written = asking.get(read.question(), () -> kept.get(read.question()), () -> ask(read, memberId));
            int left = budget.left(memberId);
            return written.sentences().isEmpty() ? AnswerView.none(NOT_FOUND, left)
                    : view(board, listed, read.posts(), written, left);
        } catch (NoAnswer e) {
            return AnswerView.none(e.getMessage(), budget.left(memberId));
        }
    }

    private WrittenAnswer ask(FoundPosts.Read read, Long memberId) {
        if (budget.usedUp()) {
            throw new NoAnswer(USED_UP);
        }
        if (!budget.take(memberId)) {
            throw new NoAnswer(NONE_LEFT);
        }
        try {
            var written = WrittenAnswer.of(ai.ask(settings.model(), prompts::rules, read.question(), WrittenAnswer.MAX_ANSWER_TOKENS), read.posts().size());
            kept.put(read.question(), written);
            return written;
        } catch (AiChat.Unavailable | AiChat.Refused e) {
            // AiChat has told the administrators what they can mend.
            budget.giveBack(memberId);
            throw new NoAnswer(LATER);
        }
    }

    /** The posts the answer names, numbered anew in the order it names them. */
    private static AnswerView view(Board board, PostLister.Listed listed, List<FoundPosts.Post> posts, WrittenAnswer written, int left) {
        var used = written.sentences().stream().flatMap(sentence -> sentence.posts().stream()).distinct().toList();
        var sources = new ArrayList<AnswerView.Source>();
        for (var number : used) {
            var row = posts.get(number - 1).row();
            sources.add(new AnswerView.Source(sources.size() + 1, row.title(), row.author(), PostLinks.post(board.getCode(), row.id())));
        }
        return new AnswerView(written.sentences().stream().map(sentence -> new AnswerView.Sentence(sentence.text(),
                sentence.posts().stream().map(number -> used.indexOf(number) + 1).sorted().toList())).toList(),
                scope(listed, posts.size()), sources, left, null);
    }

    /** "일반판매, 판매중인 글에서 찾음"; of a longer list also how many were read. */
    private static String scope(PostLister.Listed listed, int read) {
        var search = listed.list().search();
        var category = listed.categories().stream().filter(one -> one.id().equals(search.category())).map(CategoryView::name);
        var narrowed = Stream.of(category, search.without() == null ? Stream.<String>empty() : Stream.of("일반판매"),
                        Stream.ofNullable(search.state()).map(state -> state.label() + "인"),
                        search.photos() ? Stream.of("사진 있는") : Stream.<String>empty())
                .flatMap(parts -> parts).collect(Collectors.joining(", "));
        var among = narrowed.isEmpty() ? "검색에 나온 글" : narrowed + " 글";
        return listed.list().total() > read ? among + " 가운데 " + read + "개를 읽음" : among + "에서 찾음";
    }
}
