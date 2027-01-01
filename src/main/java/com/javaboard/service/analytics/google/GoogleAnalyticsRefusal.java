package com.javaboard.service.analytics.google;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/** Google Analytics gave no numbers; the message tells the administrator why and what to do. */
public class GoogleAnalyticsRefusal extends BusinessException {

    GoogleAnalyticsRefusal(String reason) {
        super(HttpStatus.BAD_REQUEST, "propertyId", reason);
    }

    /** The account must be connected (again): taken back at Google, unused for long, or the client's secret changed. */
    public static class Disconnected extends GoogleAnalyticsRefusal {
        Disconnected() {
            super("구글 계정과 연결이 끊겼습니다. 구글 계정으로 다시 연결하세요.");
        }
    }
}
