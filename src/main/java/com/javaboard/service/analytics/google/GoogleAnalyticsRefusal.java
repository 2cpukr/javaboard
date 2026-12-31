package com.javaboard.service.analytics.google;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

/** Google Analytics gave no numbers; the message tells the administrator why and what to do. */
public class GoogleAnalyticsRefusal extends BusinessException {

    GoogleAnalyticsRefusal(String reason) {
        super(HttpStatus.BAD_REQUEST, "propertyId", reason);
    }
}
