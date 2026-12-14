package com.javaboard.repository.popup;

import com.javaboard.domain.popup.PopupType;

/** A popup's id, name and type, without its content. */
public record PopupLabel(Long id, String name, PopupType type) {
}
