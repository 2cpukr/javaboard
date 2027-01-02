package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.common.ShownValues;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The footer (꼬리말) a member writes once and that stands under every post opened from their collection. Written with
 * the web editor, held to the same rules as a post's text ({@link RichDocuments}), shorter ({@link CollectionFooterForm}).
 */
@Service
public class CollectionFooters {

    /** Where the footer's editor uploads its pictures. */
    public static final String UPLOADS = "/my/collection/footer/images";
    static final int MAX_IMAGES = 10;

    private final CollectionEditor editor;
    private final CollectionImages images;
    private final RichDocuments documents;
    private final EditorFeatures features;
    private final Validator validator;

    public CollectionFooters(CollectionEditor editor, CollectionImages images, RichDocuments documents,
                             EditorFeatures features, Validator validator) {
        this.editor = editor;
        this.images = images;
        this.documents = documents;
        this.features = features;
        this.validator = validator;
    }

    /** The footer as the form starts: the member's own, or an empty one ({@code null} collection: none made yet). */
    public CollectionFooterForm form(PostCollection collection) {
        var form = collection == null || collection.getFooterDoc() == null ? new CollectionFooterForm()
                : new CollectionFooterForm(collection.getFooterText(), collection.getFooterDoc());
        form.setShown(mark(collection));
        return form;
    }

    /** The editor starting from the form's document (its text when there is none one can read). */
    public EditorFormView editor(CollectionFooterForm form) {
        return editor(form, UPLOADS);
    }

    /** {@code uploads}: where this footer's editor sends its pictures. */
    public EditorFormView editor(CollectionFooterForm form, String uploads) {
        return features.form(document(form), uploads, CollectionImages.SHOWN, images.maxBytes());
    }

    private String document(CollectionFooterForm form) {
        if (form.getContentDoc() != null && !form.getContentDoc().isBlank()) {
            try {
                return documents.check(form.getContentDoc()).json();
            } catch (BusinessException unreadable) {
                // Falls back to the text.
            }
        }
        return RichDocuments.fromText(form.getContent());
    }

    /** Saves the footer (409 on {@code content} when it is refused); an empty one takes it away. */
    @Transactional
    public void save(Long memberId, CollectionFooterForm form) {
        save(editor.of(memberId), form);
    }

    @Transactional
    public void save(CollectionChanger changer, CollectionFooterForm form) {
        var sent = form.getContentDoc();
        var checked = documents.check(sent == null || sent.isBlank() ? RichDocuments.fromText(form.getContent()) : sent);
        var text = checked.text().strip();
        validator.validateValue(CollectionFooterForm.class, "content", text).stream().findFirst().ifPresent(problem -> {
            throw refused(problem.getMessage());
        });
        if (checked.images().size() > MAX_IMAGES) {
            throw refused("꼬리말에는 그림을 " + MAX_IMAGES + "개까지 넣을 수 있습니다.");
        }
        changer.change("footer", collection -> {
            if (ShownValues.changed(form.getShown(), mark(collection))) {
                throw refused("그사이 다른 사람이나 다른 창에서 꼬리말이 바뀌어 저장하지 않았습니다. 쓴 글을 복사해 두고 이 화면을 다시 열어 고쳐 주세요.");
            }
            images.keepInFooter(collection, checked.images());
            boolean empty = text.isEmpty() && checked.images().isEmpty();
            collection.changeFooter(empty ? null : checked.json(), empty ? null : text);
        });
    }

    private static String mark(PostCollection collection) {
        return ShownValues.mark(collection == null ? null : collection.getFooterDoc());
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "content", message);
    }

    /** The footer's HTML, made by the site from the stored document; {@code null} for none. */
    @Transactional(readOnly = true)
    public String html(PostCollection collection) {
        if (collection.getFooterDoc() == null) {
            return null;
        }
        List<PostCollectionImage> pictures = images.ofFooter(collection);
        var html = documents.render(collection.getFooterDoc(), new RenderContext(pictures.stream()
                .collect(Collectors.toMap(PostCollectionImage::getId, image -> new RenderContext.ImageView(
                        CollectionImages.url(image.getId()), image.shownWidth(), image.shownHeight())))));
        return html.isBlank() ? null : html;
    }
}
