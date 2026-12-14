package com.javaboard.dto.common;

import org.springframework.data.domain.Page;

/**
 * A page of a newest-first list read from where the reader left off (keyset paging): {@code older} is the last row's
 * id ("다음" reads the rows below it), {@code newer} the first row's ("이전" reads the rows above it); null on an
 * empty page.
 */
public record KeyedPage<T>(Page<T> page, Long older, Long newer) {
}
