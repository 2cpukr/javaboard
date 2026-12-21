package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.settings.ServiceTimeZone;
import org.springframework.core.annotation.Order;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 구인: each post has a closing date ({@link #DEADLINE}, starting the board's {@link #DEFAULT_DAYS} ahead), and its
 * author (or a board manager) may close it at once (service/board/jobs; {@link #CLOSED} in {@link #STATUS}). A closed
 * post, or one past its closing date (in the service time zone), shows its content only to its author, the board's
 * managers and members who commented on it; everyone else sees only 마감된 공고입니다. or 기간이 지난 공고입니다.
 * (docs/FEATURES.md "구인 boards").
 */
@Component
@Order(80)
public class JobBoardSkin implements BoardSkin {

    public static final String ID = "jobs";
    public static final ExtraColumn STATUS = ExtraColumn.TEXT_1;
    public static final ExtraColumn DEADLINE = ExtraColumn.DATE_1;
    public static final String CLOSED = "CLOSED";
    public static final String DEFAULT_DAYS = "defaultDays";
    public static final String CLOSED_NOTICE = "마감된 공고입니다.";
    public static final String EXPIRED_NOTICE = "기간이 지난 공고입니다.";
    /** How far ahead a closing date may be. */
    public static final int MAX_DAYS = 365;

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("M.d");

    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final ArticleCommentRepository comments;
    private final ServiceTimeZone timeZone;

    public JobBoardSkin(ArticleRepository articles, ArticleCommentRepository comments, ServiceTimeZone timeZone,
            ArticleSummaryRepository summaries) {
        this.summaries = summaries;
        this.articles = articles;
        this.comments = comments;
        this.timeZone = timeZone;
    }

    /** A job on its page: its closing date, whether it is closed or past it, and whether the viewer posted it. */
    public record Job(LocalDate deadline, boolean closed, boolean expired, boolean poster) {

        public boolean open() {
            return !closed && !expired;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "구인";
    }

    @Override
    public String listFragment() {
        return "board/skins/basic :: list";
    }

    @Override
    public List<SkinField> fields() {
        return List.of(SkinField.date("deadline", "마감일", DEADLINE).mandatory());
    }

    @Override
    public List<SkinOption> options() {
        return List.of(SkinOption.number(DEFAULT_DAYS, "기본 구인 기간(일)", 1, MAX_DAYS, 28));
    }

    @Override
    public Map<String, String> startingExtras(Board board) {
        return Map.of("deadline", today().plusDays(optionValues(board).number(DEFAULT_DAYS)).toString());
    }

    @Override
    public Map<Long, RowBadge> rowBadges(Board board, ArticleListView list) {
        var badges = new HashMap<Long, RowBadge>();
        for (var article : summaries.findAllById(list.ids())) {
            var job = job(article, null);
            if (job.closed()) {
                badges.put(article.getId(), new RowBadge("마감", true));
            } else if (job.expired()) {
                badges.put(article.getId(), new RowBadge("기간 만료", true));
            } else if (job.deadline() != null) {
                badges.put(article.getId(), new RowBadge("~" + job.deadline().format(SHORT), false));
            }
        }
        return badges;
    }

    @Override
    public Map<String, Object> postExtras(Board board, Article article, Long viewerId) {
        return Map.of("job", job(article, viewerId));
    }

    @Override
    public String postFragment() {
        return "board/skins/jobs :: post";
    }

    @Override
    public String closedNotice(ArticleHead article) {
        var job = job(article, null);
        return job.closed() ? CLOSED_NOTICE : job.expired() ? EXPIRED_NOTICE : null;
    }

    @Override
    public Optional<Specification<Article>> openPosts() {
        return Optional.of((root, query, cb) -> {
            var status = root.get("extras").get("text1");
            var deadline = root.get("extras").<LocalDate>get("date1");
            return cb.and(cb.or(cb.isNull(status), cb.notEqual(status, CLOSED)),
                    cb.or(cb.isNull(deadline), cb.greaterThanOrEqualTo(deadline, today())));
        });
    }

    /** A closed job's commenters keep seeing it (only they could comment, as it was open then). */
    @Override
    public boolean showsSecretTo(ArticleHead article, Long viewerId) {
        return closedNotice(article) != null && comments.hasCommented(article.getBoard().getId(), article.getId(), viewerId);
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=OFF listScope=ALL usePoll=false popularEnabled=false";
    }

    public Job job(ArticleHead article, Long viewerId) {
        var deadline = article.getExtras().get(DEADLINE) instanceof LocalDate date ? date : null;
        return new Job(deadline, CLOSED.equals(article.getExtras().get(STATUS)),
                deadline != null && deadline.isBefore(today()), viewerId != null && article.isWrittenBy(viewerId));
    }

    /** Today in the service time zone, where people's dates are. */
    public LocalDate today() {
        return LocalDate.now(timeZone.zone());
    }
}
