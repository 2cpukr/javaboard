package com.javaboard.controller.site;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Which place of the bar at the bottom of a phone (fragments/phone-bar) the page being drawn belongs to, by its
 * address: {@code home} (the lists over every board too), {@code boards}, {@code notifications}, {@code messages}, {@code my} or {@code login}, and
 * nothing for a page of none of them (a search, a policy). Templates: {@code @phoneBar.here()}.
 */
@Component("phoneBar")
public class PhoneBar {

    private static final Map<String, String> PLACES = new LinkedHashMap<>();

    static {
        PLACES.put("/recent", "home");
        PLACES.put("/popular", "home");
        PLACES.put("/links", "home");
        PLACES.put("/boards", "boards");
        PLACES.put("/write", "boards");
        PLACES.put("/notifications", "notifications");
        PLACES.put("/messages", "messages");
        PLACES.put("/my", "my");
        PLACES.put("/login", "login");
    }

    public String here() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? here(attributes.getRequest()) : "";
    }

    static String here(HttpServletRequest request) {
        var path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.isEmpty() || path.equals("/")) {
            return "home";
        }
        for (var place : PLACES.entrySet()) {
            if (path.equals(place.getKey()) || path.startsWith(place.getKey() + "/")) {
                return place.getValue();
            }
        }
        return "";
    }
}
