package com.javaboard.dto.app;

import com.javaboard.service.posting.PostingWait;
import io.swagger.v3.oas.annotations.media.Schema;

/** Why the member may not write yet, told by the app before they write ({@link PostingWait}). */
@Schema(description = "아직 쓸 수 없는 까닭과 언제부터 쓸 수 있는지")
public record AppWait(@Schema(description = "까닭. 예: 10분에 1개까지 쓸 수 있습니다.") String reason,
                      @Schema(description = "언제부터. 예: 16:45부터 다시 쓸 수 있습니다. 포인트가 모자라면 지금 있는 포인트") String then,
                      @Schema(description = "그때까지 남은 시간(밀리초). 포인트가 모자라면 하루") long millis) {

    /** {@code null} for a member who may write. */
    public static AppWait of(PostingWait wait) {
        return wait == null ? null : new AppWait(wait.reason(), wait.then(), wait.millisLeft());
    }
}
