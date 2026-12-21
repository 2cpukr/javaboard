package com.javaboard.dto.common;

import jakarta.validation.constraints.NotNull;

/** One place up or down in an ordered list on an admin screen (the ▲▼ buttons' request body). */
public record MoveRequest(@NotNull(message = "옮길 방향(UP·DOWN)을 정하세요.") MoveDirection direction) {
}
