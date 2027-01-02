package com.javaboard.service.member;

import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.member.BioForm;

/**
 * Profile texts written in the web editor. The member module does not know the editor; {@code service/memberbio} does this
 * for it.
 */
public interface BioDocuments {

    /** What is kept of one: its words and its document. */
    record Written(String text, String doc) {
    }

    /** Checks what the browser sent like the plain text, the addresses behind its links too; refused with 409 on {@code content}. */
    Written check(String doc);

    /** The editor starting from what the form holds: its document, or its plain text. */
    EditorFormView editor(BioForm form);

    /** The HTML of a stored document, made by the site; {@code null} for none or when nothing of it may be shown. */
    String html(String doc);

    /** The text with, on lines of their own, the addresses its document's links hide; the text alone without a document. */
    String words(String text, String doc);
}
