package com.javaboard.service.board.skin;

import com.javaboard.domain.board.BoardSettings;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Title and date lines. */
@Component
@Order(10)
class BasicLatestSkin implements LatestSkin {

    @Override
    public String id() {
        return BoardSettings.DEFAULT_SKIN;
    }

    @Override
    public String label() {
        return "기본";
    }

    @Override
    public String description() {
        return "최근 글 제목 다섯 개";
    }

    @Override
    public String widgetFragment() {
        return "board/latest/basic :: widget";
    }
}
