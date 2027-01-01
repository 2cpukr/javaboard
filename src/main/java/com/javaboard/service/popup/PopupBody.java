package com.javaboard.service.popup;

import com.javaboard.domain.board.ContentFormat;
import com.javaboard.domain.popup.Popup;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.popup.PopupRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * A popup's body: plain text, or a web editor document checked like a post's ({@link RichDocuments}: only the parts
 * allowed now, HTML always written by the site) whose images are the popup's own ({@link PopupImageService}).
 */
@Component
public class PopupBody {

    /** A checked body: its format, plain text, document (RICH) and the editor images it shows. */
    public record Checked(ContentFormat format, String text, String doc, Set<Long> images) {

        /** Nothing to see: no text, and no picture or video, which the plain text names. */
        public boolean isEmpty() {
            return text.isBlank();
        }
    }

    private final RichDocuments documents;
    private final EditorFeatures features;
    private final PopupImageService images;

    public PopupBody(RichDocuments documents, EditorFeatures features, PopupImageService images) {
        this.documents = documents;
        this.features = features;
        this.images = images;
    }

    public Checked check(PopupRequest request) {
        if (request.contentFormat() != ContentFormat.RICH) {
            return new Checked(ContentFormat.TEXT, request.content(), null, Set.of());
        }
        var checked = documents.check(request.contentDoc() == null ? RichDocuments.fromText(request.content())
                : request.contentDoc());
        if (checked.text().length() > PopupRequest.MAX_CONTENT) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "content", "내용은 10,000자 이하로 입력하세요.");
        }
        return new Checked(ContentFormat.RICH, checked.text(), checked.json(), checked.images());
    }

    /** The HTML of a RICH popup with its own images; null for a text popup. */
    public String html(Popup popup, Map<Long, RenderContext.ImageView> shownImages) {
        if (popup.getContentFormat() != ContentFormat.RICH || popup.getContentDoc() == null) {
            return null;
        }
        return documents.render(popup.getContentDoc(), new RenderContext(shownImages));
    }

    /** The form's editor, starting from the popup's document (or its text, or nothing for a new popup). */
    public EditorFormView editor(Popup popup) {
        return editor(popup, Map.of());
    }

    /** The same with the popup's images renumbered ({@code copies}: old to new), for the form of a copy. */
    public EditorFormView editor(Popup popup, Map<Long, Long> copies) {
        String doc = null;
        if (popup != null && popup.getContentDoc() != null) {
            try {
                doc = documents.check(RichDocuments.renumberImages(popup.getContentDoc(), copies)).json();
            } catch (BusinessException unreadable) {
                // start from its text below
            }
        }
        if (doc == null) {
            doc = RichDocuments.fromText(popup == null ? "" : popup.getContent());
        }
        return features.form(doc, PopupImageService.ADMIN_URL, images.maxBytes());
    }
}
