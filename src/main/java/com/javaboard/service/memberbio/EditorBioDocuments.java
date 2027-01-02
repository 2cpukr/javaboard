package com.javaboard.service.memberbio;

import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.member.BioForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.editor.EditorFeatures;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import com.javaboard.service.member.BioDocuments;
import com.javaboard.service.wordfilter.WordFilter;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Profile texts in the web editor: a few of its tools only ({@link #TOOLS}, and of them what administrators allow), as the
 * popup they are read in is small (user decision 2027-01-02). The document is checked like a post's, its words like a
 * plain profile text.
 */
@Component
public class EditorBioDocuments implements BioDocuments {

    static final Set<String> TOOLS = Set.of("bold", "bulletList", "highlight", "textColor", "link");
    /** A profile is short: more than this is formatting or addresses nobody reads. */
    static final int MAX_JSON = 100_000;

    private final RichDocuments documents;
    private final EditorFeatures features;
    private final Validator validator;
    private final WordFilter wordFilter;

    public EditorBioDocuments(RichDocuments documents, EditorFeatures features, Validator validator,
                              WordFilter wordFilter) {
        this.documents = documents;
        this.features = features;
        this.validator = validator;
        this.wordFilter = wordFilter;
    }

    @Override
    public Written check(String doc) {
        if (doc.length() > MAX_JSON) {
            throw refused("꾸밈이나 링크가 너무 많습니다. 줄여 주세요.");
        }
        var checked = documents.check(doc, TOOLS::contains);
        requireValid(checked.text());
        RichDocuments.addresses(checked.json()).forEach(address -> wordFilter.findInContent(address).ifPresent(word -> {
            throw refused("링크 주소에 금지어가 들어 있어 저장할 수 없습니다: " + word);
        }));
        return new Written(checked.text(), checked.json());
    }

    private void requireValid(String text) {
        validator.validateValue(BioForm.class, "content", text).stream().findFirst().ifPresent(problem -> {
            throw refused(problem.getMessage());
        });
    }

    @Override
    public EditorFormView editor(BioForm form) {
        return features.formWith(TOOLS::contains, startingDocument(form), "/my/profile");
    }

    private String startingDocument(BioForm form) {
        if (form.isRich()) {
            try {
                return documents.check(form.getContentDoc(), TOOLS::contains).json();
            } catch (BusinessException unreadable) {
                // Falls back to the text.
            }
        }
        return RichDocuments.fromText(form.getContent());
    }

    @Override
    public String html(String doc) {
        if (doc == null) {
            return null;
        }
        var html = documents.render(doc, new RenderContext(Map.of()), TOOLS::contains);
        return html.isBlank() ? null : html;
    }

    @Override
    public String words(String text, String doc) {
        if (doc == null) {
            return text;
        }
        var hidden = RichDocuments.addresses(doc).stream().filter(address -> !text.contains(address)).collect(Collectors.joining("\n"));
        return hidden.isEmpty() ? text : text + "\n" + hidden;
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "content", message);
    }
}
