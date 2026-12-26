package com.javaboard.dto.poll;

import com.javaboard.dto.common.ShownValues;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * The poll form page: the poll's values ({@code form}); with {@code locked} members voted and only the end may change.
 */
public record PollEditing(PollForm form, boolean locked) {

    /** Refuses a form that was opened before the poll was changed elsewhere (another tab, the app). */
    public void requireShownBy(PollForm sent) {
        if (ShownValues.changed(sent.getShown(), form.getShown())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 곳에서 이 투표가 바뀌어 저장하지 않았습니다. 글로 돌아가 다시 열면 지금 값이 보입니다.");
        }
    }
}
