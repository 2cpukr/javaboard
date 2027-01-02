package com.javaboard.dto.collection;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;
import jakarta.validation.constraints.Size;

/**
 * The footer of a member's collection as the web editor sends it: {@code contentDoc} the document, {@code content} its
 * text. The rules are for the text the server takes from the document.
 */
public class CollectionFooterForm {

    public static final int MAX = 1_000;

    @Size(max = MAX, message = "꼬리말은 {max}자까지 쓸 수 있습니다.")
    @PlainText(multiline = true, message = "꼬리말에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content = "";

    private String contentDoc;

    /** The mark of the footer the form was opened with ({@link com.javaboard.dto.common.ShownValues}). */
    private String shown;

    public CollectionFooterForm() {
    }

    public CollectionFooterForm(String content, String contentDoc) {
        this.content = content;
        this.contentDoc = contentDoc;
    }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? "" : content.strip(); }
    public String getContentDoc() { return contentDoc; }
    public void setContentDoc(String contentDoc) { this.contentDoc = contentDoc; }
    public String getShown() { return shown; }
    public void setShown(String shown) { this.shown = shown; }
}
