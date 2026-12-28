package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleExtras;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.dto.common.MisleadingText;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.wordfilter.WordFilter;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The values a post's board skin keeps ({@link BoardSkin#fields()}, stored in the post's spare columns): the fields
 * of a board for its post form, the typed values checked and stored when a post is saved ({@link ArticleSavedEvent},
 * in the same transaction; a refusal shows on the form next to the field and nothing is saved), and the values shown
 * on the post page. Columns a skin does not declare are left as they are.
 */
@Component
public class SkinFields {

    /** A value as shown on the post page; {@code masked} when it is personal and this reader sees it hidden in part. */
    public record Shown(String label, String value, boolean masked) {

        public Shown(String label, String value) {
            this(label, value, false);
        }
    }

    private final BoardSkins skins;
    private final WordFilter wordFilter;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public SkinFields(BoardSkins skins, WordFilter wordFilter, EntityManager entityManager, ApplicationEventPublisher events) {
        this.skins = skins;
        this.wordFilter = wordFilter;
        this.entityManager = entityManager;
        this.events = events;
    }

    /** The fields of the board's skin, in form order. */
    public List<SkinField> of(Board board) {
        return skins.of(board.getSkin()).fields(board);
    }

    /** The fields of a first post or of a reply ({@link BoardSkin#fields(Board, boolean)}), in form order. */
    public List<SkinField> of(Board board, boolean firstPost) {
        return skins.of(board.getSkin()).fields(board, firstPost);
    }

    /** The stored values as the post form shows them, by field name. */
    public Map<String, String> formValues(Board board, ArticleExtras extras) {
        var values = new LinkedHashMap<String, String>();
        for (var field : of(board)) {
            var value = extras.get(field.column());
            values.put(field.name(), value == null ? "" : value.toString());
        }
        return values;
    }

    /**
     * The values that are set, as the post page shows them (numbers with thousands separators): the personal ones whole
     * only when {@code whole} (to the post's author).
     */
    public List<Shown> shown(Board board, ArticleExtras extras, boolean whole) {
        return of(board).stream().filter(field -> extras.get(field.column()) != null).map(field -> {
            var value = display(extras.get(field.column()));
            boolean masked = field.mask() != null && !whole;
            return new Shown(field.label(), masked ? field.mask().apply(value) : value, masked);
        }).toList();
    }

    /** The personal values that are set, whole, in the order {@link #shown} has them; the caller records who sees them. */
    public List<String> personal(Board board, ArticleExtras extras) {
        return of(board).stream().filter(field -> field.mask() != null && extras.get(field.column()) != null)
                .map(field -> display(extras.get(field.column()))).toList();
    }

    /** The name the post's skin shows for a post without an account (a visitor's 상담 문의), or {@code null}. */
    public String guestName(Board board, ArticleHead article) {
        return article.getAuthorId() == null ? skins.of(board.getSkin()).guestName(article) : null;
    }

    /** The marks these values give the posts of a list ({@link BoardSkin#badges}), by post id. */
    public Map<Long, RowBadge> badges(Board board, List<? extends ArticleHead> posts) {
        return skins.of(board.getSkin()).badges(board, posts);
    }

    /** The list as it is kept for every visitor ({@link BoardSkin#forVisitors}). */
    public ArticleListView forVisitors(Board board, ArticleListView list) {
        return skins.of(board.getSkin()).forVisitors(board, list);
    }

    @EventListener
    @Order(ArticleSavedEvent.FIELDS_ORDER)
    @Transactional(propagation = Propagation.MANDATORY)
    public void onSaved(ArticleSavedEvent event) {
        if (of(event.board()).isEmpty()) {
            return;
        }
        var article = entityManager.find(Article.class, event.articleId());
        var fields = of(event.board(), article.isFirstPost());
        if (fields.isEmpty()) {
            return;
        }
        var before = article.getExtras();
        article.useExtras(read(fields, event.form().getExtras(), before));
        events.publishEvent(new SkinFieldsSavedEvent(event.board(), article, before));
    }

    /** The typed values checked against the fields; 409 on {@code extras[name]} for the first one refused. */
    ArticleExtras read(List<SkinField> fields, Map<String, String> typed, ArticleExtras current) {
        var values = new EnumMap<ExtraColumn, Object>(ExtraColumn.class);
        for (var field : fields) {
            var raw = Objects.requireNonNullElse(typed.get(field.name()), "").strip();
            if (raw.isEmpty()) {
                if (field.required()) {
                    throw refused(field, field.label() + " 칸을 입력하세요.");
                }
                values.put(field.column(), null);
                continue;
            }
            values.put(field.column(), switch (field.kind()) {
                case TEXT -> text(field, raw);
                case NUMBER -> number(field, raw);
                case DATE -> date(field, raw);
            });
        }
        return current.with(values);
    }

    private String text(SkinField field, String value) {
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            throw refused(field, field.label() + " 칸에 줄바꿈이나 제어 문자는 넣을 수 없습니다.");
        }
        var misleading = MisleadingText.refusal(value);
        if (misleading != null) {
            throw refused(field, misleading);
        }
        if (!field.choices().isEmpty() && !field.choices().contains(value)) {
            throw refused(field, field.label() + " 칸은 목록에서 고르세요.");
        }
        if (value.length() > field.maxLength()) {
            throw refused(field, field.label() + " 칸은 " + field.maxLength() + "자 이하로 입력하세요.");
        }
        if (field.pattern() != null && !value.matches(field.pattern())) {
            throw refused(field, field.label() + " 칸은 " + field.example() + " 형식으로 입력하세요.");
        }
        wordFilter.findInContent(value).ifPresent(word -> {
            throw refused(field, "금지어가 들어 있어 저장할 수 없습니다: " + word);
        });
        return value;
    }

    private static Long number(SkinField field, String value) {
        try {
            long number = Long.parseLong(value.replace(",", ""));
            if (number >= field.min() && number <= field.max()) {
                return number;
            }
        } catch (NumberFormatException e) {
            // Refused below.
        }
        throw refused(field, field.label() + " 칸에는 " + String.format("%,d", field.min()) + " 이상 "
                + String.format("%,d", field.max()) + " 이하의 숫자를 입력하세요.");
    }

    private static LocalDate date(SkinField field, String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw refused(field, field.label() + " 칸에는 날짜를 입력하세요(예: 2026-12-31).");
        }
    }

    private static String display(Object value) {
        return value instanceof Long number ? String.format("%,d", number) : value.toString();
    }

    private static BusinessException refused(SkinField field, String message) {
        return new BusinessException(HttpStatus.CONFLICT, "extras[" + field.name() + "]", message);
    }
}
