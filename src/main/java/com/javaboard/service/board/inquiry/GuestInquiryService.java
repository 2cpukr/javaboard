package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.GuestInquiryForm;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.board.text.WriteTemplates;
import com.javaboard.service.policy.PolicyDocumentService;
import com.javaboard.service.policy.PolicyDocuments;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Takes a 상담 문의 ({@link GuestInquiryBoardSkin}) as a post of the visitor ({@code null}) or member who asks: saved
 * like any post (the visitor or member writing limits, the skin's checks of name and contact, audited without them),
 * always secret, with the consent kept in the post ({@link GuestInquiryBoardSkin#CONSENT}: when, and the day the
 * consent text was last changed), and the board's managers are told ({@link NotificationType#INQUIRY}, with the title
 * but not who asked). Refused while the consent text is not written.
 */
@Service
public class GuestInquiryService {

    private final ArticleService articles;
    private final PolicyDocumentService policies;
    private final UserProfileRepository profiles;
    private final EntityManager entityManager;
    private final BoardManagers managers;
    private final GuestInquiryMine mine;

    public GuestInquiryService(ArticleService articles, PolicyDocumentService policies, UserProfileRepository profiles,
                               EntityManager entityManager, BoardManagers managers, GuestInquiryMine mine) {
        this.managers = managers;
        this.mine = mine;
        this.articles = articles;
        this.policies = policies;
        this.profiles = profiles;
        this.entityManager = entityManager;
    }

    /** The consent document, once administrators have written it. */
    public Optional<PolicyDocumentView> consent() {
        return policies.find(PolicyDocuments.INQUIRY).filter(PolicyDocumentView::written);
    }

    /** An empty form (the text starts as the board's write template); a member's name and contact start as their nickname and email. */
    @Transactional(readOnly = true)
    public GuestInquiryForm blank(Board board, Long memberId) {
        var form = new GuestInquiryForm();
        form.setContent(WriteTemplates.startingContent(board));
        if (memberId != null) {
            profiles.findById(memberId).ifPresent(profile -> {
                form.getExtras().put("name", profile.getNickname());
                form.getExtras().put("contact", profile.getEmail());
            });
        }
        return form;
    }

    /**
     * Saves the question; a form whose hidden box was filled (a robot) is dropped without a word.
     *
     * @param memberId the member asking, or {@code null} for a visitor
     */
    @Transactional
    public void submit(Board board, GuestInquiryForm form, Long memberId, BoardPermissions permissions) {
        var consent = consent().orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT,
                "상담 문의 동의서가 준비되지 않아 지금은 문의를 받을 수 없습니다."));
        if (form.getWebsite() != null && !form.getWebsite().isBlank()) {
            return;
        }
        var password = memberId == null ? GuestInquiryMine.checked(form.getPassword()) : null;
        var post = new ArticleForm(form.getTitle(), form.getContent(), false);
        var extras = new LinkedHashMap<String, String>();
        extras.put("name", form.getExtras().get("name"));
        extras.put("contact", form.getExtras().get("contact"));
        post.setExtras(extras);
        var id = articles.write(board, memberId, post, permissions);
        var article = entityManager.find(Article.class, id);
        article.markSecret(true);
        article.useExtras(article.getExtras().with(Map.of(GuestInquiryBoardSkin.CONSENT,
                GuestInquiryBoardSkin.CONSENT_PREFIX + Instant.now() + ", policy=" + consent.updatedAt())));
        if (password != null) {
            mine.keep(id, password);
        }
        managers.tell(board.getId(), NotificationType.INQUIRY, memberId, id, "/boards/" + board.getCode() + "/" + id, null);
    }
}
