package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.GuestInquiryKey;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.GuestInquiryKeyRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.function.SingletonSupplier;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

/**
 * A visitor's own 상담 문의 (user decision 2026-12-20): the password they chose when asking is kept as a hash
 * ({@link GuestInquiryKey}); with the contact they gave and that password they see their questions, change one until
 * it is answered and delete one at any time. Members use their account instead. The key goes with the question.
 */
@Service
public class GuestInquiryMine {

    /** The most questions one contact finds. */
    static final int MOST = 50;
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 64;

    /** One question as its asker sees it in the list. */
    public record Row(Long id, String title, String date, boolean answered) {
    }

    private final GuestInquiryKeyRepository keys;
    private final ArticleRepository articles;
    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService query;
    private final ArticleService service;
    private final CommentQueryService comments;
    private final PasswordEncoder passwords;
    private final Supplier<String> unusedHash;
    private final DisplayTime displayTime;

    public GuestInquiryMine(GuestInquiryKeyRepository keys, ArticleRepository articles, ArticleSummaryRepository summaries,
                            ArticleQueryService query, ArticleService service, CommentQueryService comments,
                            PasswordEncoder passwords, DisplayTime displayTime) {
        this.keys = keys;
        this.articles = articles;
        this.summaries = summaries;
        this.query = query;
        this.service = service;
        this.comments = comments;
        this.passwords = passwords;
        this.unusedHash = SingletonSupplier.of(() -> passwords.encode("no inquiry"));
        this.displayTime = displayTime;
    }

    /** Keeps the visitor's password for a question just sent; 409 next to the box when it is too short or long. */
    @Transactional
    public void keep(Long articleId, String password) {
        keys.save(new GuestInquiryKey(articleId, passwords.encode(checked(password))));
    }

    /** Checks a new password before the question is saved (409 on {@code password}). */
    public static String checked(String password) {
        var value = password == null ? "" : password;
        if (value.length() < PASSWORD_MIN || value.length() > PASSWORD_MAX) {
            throw new BusinessException(HttpStatus.CONFLICT, "password",
                    "비밀번호는 " + PASSWORD_MIN + "~" + PASSWORD_MAX + "자로 입력하세요.");
        }
        return value;
    }

    /** The ids of the visitor's questions on the board with this contact and password; empty when none match. */
    @Transactional(readOnly = true)
    public List<Long> find(Board board, String contact, String password) {
        var asked = GuestContact.of(contact);
        if (asked.isEmpty() || password == null || password.isEmpty()) {
            return List.of();
        }
        var ids = articles.findVisitorPostIds(board.getId(), asked.value(), asked.phone(), PageRequest.of(0, MOST));
        if (ids.isEmpty()) {
            // As slow as a wrong password, so the time does not tell who has asked (a phone number or email).
            passwords.matches(password, unusedHash.get());
            return List.of();
        }
        return keys.findAllById(ids).stream().filter(key -> passwords.matches(password, key.getPasswordHash()))
                .map(GuestInquiryKey::getArticleId).sorted(Comparator.reverseOrder()).toList();
    }

    /** The questions among {@code ids} that are still there, newest first, with whether each was answered. */
    @Transactional(readOnly = true)
    public List<Row> rows(Board board, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var answered = comments.answered(board.getId(), ids);
        return summaries.findAllById(ids).stream().filter(article -> article.getBoard().getId().equals(board.getId()))
                .sorted(Comparator.comparing(ArticleSummary::getId).reversed())
                .map(article -> new Row(article.getId(), article.getTitle(), displayTime.formatShort(article.getCreatedAt()),
                        answered.contains(article.getId())))
                .toList();
    }

    /** The question to change: refused (409) once answered. */
    @Transactional(readOnly = true)
    public Article editable(Board board, Long id) {
        var article = query.find(board, id);
        if (!comments.answered(board.getId(), List.of(id)).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "답변이 달린 문의는 고칠 수 없습니다. 지우고 다시 문의해 주세요.");
        }
        return article;
    }

    /** Changes the title and text; the name and contact stay as they were sent. */
    @Transactional
    public void edit(Board board, Long id, String title, String content) {
        // Locked before it is read, so the post is read once, as it is now (ArticleService locks it again for the edit).
        query.lock(board, id);
        var article = editable(board, id);
        var form = new ArticleForm(title, content, false);
        var extras = new LinkedHashMap<String, String>();
        extras.put("name", (String) article.getExtras().get(GuestInquiryBoardSkin.NAME));
        extras.put("contact", (String) article.getExtras().get(GuestInquiryBoardSkin.CONTACT));
        form.setExtras(extras);
        service.editAsVisitor(board, id, form);
    }

    @Transactional
    public void delete(Board board, Long id) {
        service.deleteAsVisitor(board, id);
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        keys.deleteById(event.articleId());
    }
}
