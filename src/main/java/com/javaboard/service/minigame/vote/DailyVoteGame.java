package com.javaboard.service.minigame.vote;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.minigame.MiniGame;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** The daily vote among the mini games and the sidebar's shortcuts, where it stands before the attendance check. */
@Component
public class DailyVoteGame implements MiniGame {

    public static final String KEY = "vote";
    public static final String NAME = "오늘의 한 표";
    public static final String PATH = "/games/vote";
    public static final String OFF = "오늘의 한 표를 쓰지 않습니다.";

    private final DailyVoteSettings settings;

    public DailyVoteGame(DailyVoteSettings settings) {
        this.settings = settings;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String summary() {
        return "하루에 하나, 둘 중 하나를 골라요.";
    }

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public String icon() {
        return "games/vote :: icon";
    }

    @Override
    public boolean enabled() {
        return settings.enabled();
    }

    /** No screen in the app yet. */
    @Override
    public boolean inApp() {
        return false;
    }

    @Override
    public int order() {
        return -10;
    }

    /** 404 while the administrator has it off. */
    void requireOn() {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, OFF);
        }
    }
}
