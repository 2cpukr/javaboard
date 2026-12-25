package com.javaboard.dto.popup;

import com.javaboard.dto.editor.EditorFormView;

/**
 * The popup form ({@code admin/popup-edit}): the popup's values as inputs ({@code null} id for a new one; times as
 * {@code yyyy-MM-ddTHH:mm} in the service time zone) and the web editor starting from its document.
 */
public record PopupEditView(Long id, String name, String type, String placement, String audience, String startsAtInput,
                            String endsAtInput, int width, int height, Integer positionTop, Integer offsetX,
                            String backgroundImage, String backgroundUrl, boolean imageFill, String contentFormat, String text,
                            EditorFormView editor, String linkUrl, boolean openInNewWindow, int hideDays,
                            int sortOrder, boolean active) {
}
