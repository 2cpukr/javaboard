package com.javaboard.dto.poll;

import com.javaboard.dto.common.ShownValues;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * The poll form page: the poll's values ({@code form}); with {@code locked} only the end may change (members voted,
 * or the time to change it is over).
 */
public record PollEditing(PollForm form, boolean locked) {

    /** Ends the mark of a poll whose end only may change, so a form opened before that is told from one of now. */
    private static final String ONLY_END = "-end";

    public static PollEditing of(PollForm form, boolean locked) {
        form.setShown(form.mark() + (locked ? ONLY_END : ""));
        return new PollEditing(form, locked);
    }

    /**
     * Refuses a form that was opened before the poll was changed elsewhere (another tab, the app), or while more than its
     * end could change: what was typed would be left out unsaid.
     */
    public void requireShownBy(PollForm sent) {
        if (locked && (sent.getShown() + ONLY_END).equals(form.getShown())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "참여한 회원이 생겼거나 고칠 수 있는 시간이 지나 저장하지 않았습니다. 글로 돌아가 다시 열면 마감 일시를 바꿀 수 있습니다.");
        }
        if (ShownValues.changed(sent.getShown(), form.getShown())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 곳에서 이 투표가 바뀌어 저장하지 않았습니다. 글로 돌아가 다시 열면 지금 값이 보입니다.");
        }
    }
}
