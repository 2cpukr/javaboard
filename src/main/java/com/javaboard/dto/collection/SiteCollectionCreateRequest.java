package com.javaboard.dto.collection;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.common.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A new site collection; {@code manager}: a username, or {@code null} for nobody yet. */
public record SiteCollectionCreateRequest(
        @NotBlank(message = "제목을 입력하세요.")
        @Size(max = SiteCollection.TITLE_LENGTH, message = "제목은 {max}자까지 쓸 수 있습니다.")
        @PlainText(message = "제목에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
        String title,
        String manager) {

    public SiteCollectionCreateRequest {
        title = title == null ? null : title.strip();
    }
}
