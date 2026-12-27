package com.javaboard.service.editor;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.editor.EditorImage;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleSavedEvent;
import jakarta.validation.Validator;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The text of posts on boards that use the web editor. When a post is saved ({@link ArticleSavedEvent}, same
 * transaction) the document the browser sent is checked ({@link RichDocuments#check}), its plain text checked like any
 * post text (length, control characters, banned words) and stored as the post's text, and the member's images in it
 * are tied to the post, copied when another post already shows them; images the post no longer shows are deleted. On a board that takes plain text the post becomes
 * plain text again. Deleting a post deletes its images.
 */
@Service
public class EditorContentService {

    private final RichDocuments documents;
    private final EditorImageRepository images;
    private final EditorImageService imageService;
    private final ArticleQueryService articles;
    private final EditorFeatures features;
    private final Validator validator;

    public EditorContentService(RichDocuments documents, EditorImageRepository images, EditorImageService imageService,
                                ArticleQueryService articles, EditorFeatures features,
                                Validator validator) {
        this.documents = documents;
        this.images = images;
        this.imageService = imageService;
        this.articles = articles;
        this.features = features;
        this.validator = validator;
    }

    /** When this sets a saved post's text from its document; listeners reading the text run after it. */

    @EventListener
    @Order(ArticleSavedEvent.TEXT_ORDER)
    public void onArticleSaved(ArticleSavedEvent event) {
        var board = event.board();
        var article = articles.find(board, event.articleId());
        Set<Long> shown = Set.of();
        if (board.getEditor().isRich()) {
            var sent = event.form().getContentDoc();
            var checked = documents.check(sent == null || sent.isBlank() ? RichDocuments.fromText(event.form().getContent()) : sent);
            requireValidText(checked.text());
            article.edit(article.getTitle(), checked.text());
            shown = checked.images();
            var copies = Map.<Long, Long>of();
            if (!shown.isEmpty()) {
                images.link(article.getId(), shown, event.memberId(), board.getId());
                copies = copyFromOtherPosts(shown, board, article.getId(), event.memberId());
            }
            article.useFormat(ContentFormat.RICH, copies.isEmpty() ? checked.json()
                    : RichDocuments.renumberImages(checked.json(), copies));
            shown = new HashSet<>(shown);
            shown.addAll(copies.values());
        } else {
            article.useFormat(ContentFormat.TEXT, null);
        }
        var keep = shown;
        imageService.delete(images.findByArticleId(article.getId()).stream().filter(image -> !keep.contains(image.getId())).toList());
    }

    /**
     * The member's own images that belong to another post (its text pasted here, or put up again) are copied for this
     * one: each post keeps its own, so deleting the other leaves these. Someone else's stay out. Old number to new.
     */
    private Map<Long, Long> copyFromOtherPosts(Set<Long> shown, Board board, Long articleId, Long memberId) {
        return copies(images.findAllById(shown).stream()
                .filter(image -> memberId != null && memberId.equals(image.getUploaderId())
                        && image.getArticleId() != null && !articleId.equals(image.getArticleId())).toList(), board, articleId);
    }

    private Map<Long, Long> copies(List<EditorImage> originals, Board board, Long articleId) {
        var renumbered = new HashMap<Long, Long>();
        for (var image : originals) {
            imageService.duplicate(image, board, articleId).ifPresent(copy -> renumbered.put(image.getId(), copy.getId()));
        }
        return renumbered;
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        imageService.delete(images.findByArticleId(event.articleId()));
    }

    /** A copied post gets copies of its images, and its document shows them. */
    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        var renumbered = copies(images.findByArticleId(event.sourceId()), event.target(), event.copyId());
        var copy = articles.find(event.target(), event.copyId());
        if (copy.getContentFormat() == ContentFormat.RICH && !renumbered.isEmpty()) {
            copy.useFormat(ContentFormat.RICH, RichDocuments.renumberImages(copy.getContentDoc(), renumbered));
        }
    }

    /** The form's editor: the document to start from (what was sent back after a refusal, the post's, or its text). */
    @Transactional(readOnly = true)
    public EditorFormView form(Board board, Long articleId, ArticleForm form) {
        var article = articleId == null ? null : articles.find(board, articleId);
        boolean rich = article != null && article.getContentFormat() == ContentFormat.RICH;
        if (!board.getEditor().isRich()) {
            return new EditorFormView(false, null, List.of(), List.of(), List.of(), null, null, 0, null, rich);
        }
        long max = imageService.maxBytes(board);
        return features.form(startingDocument(form, article == null ? null : article.getContentDoc()),
                "/boards/" + board.getCode() + "/images", max);
    }

    private String startingDocument(ArticleForm form, String stored) {
        for (var candidate : new String[] {form.getContentDoc(), stored}) {
            if (candidate != null && !candidate.isBlank()) {
                try {
                    return documents.check(candidate).json();
                } catch (BusinessException e) {
                    // fall back to the next one
                }
            }
        }
        return RichDocuments.fromText(form.getContent());
    }

    private void requireValidText(String text) {
        var problems = validator.validateValue(ArticleForm.class, "content", text);
        if (!problems.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "content", problems.iterator().next().getMessage());
        }
    }
}
