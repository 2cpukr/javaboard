package com.javaboard.service.board;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/** A post not opened because it would take points from a reader who was not asked ({@link ArticleReading#openFree}). */
public class PostPriceException extends BusinessException {

    private final long points;

    public PostPriceException(long points) {
        super(HttpStatus.FORBIDDEN, "읽을 때 포인트 " + points + "점이 드는 글입니다.");
        this.points = points;
    }

    public long points() {
        return points;
    }
}
