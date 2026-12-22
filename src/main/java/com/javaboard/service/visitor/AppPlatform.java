package com.javaboard.service.visitor;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Arrays;
import java.util.Optional;

/** The phone systems the member app is released for; each has its own versions, since the stores release apart. */
public enum AppPlatform {
    ANDROID("android", "안드로이드", "안드로이드 앱"),
    IOS("ios", "iOS", "아이폰 앱");

    /** The header every request of the app carries its platform in. */
    public static final String HEADER = "X-App-Platform";

    private final String id;
    private final String label;
    private final String appName;

    AppPlatform(String id, String label, String appName) {
        this.id = id;
        this.label = label;
        this.appName = appName;
    }

    /** The platform an app says it runs on ({@code android}, {@code ios}); empty when missing or unknown. */
    public static Optional<AppPlatform> parse(String text) {
        return Arrays.stream(values()).filter(platform -> platform.id.equalsIgnoreCase(text)).findFirst();
    }

    /** The platform of the app making this request; empty for a browser. */
    public static Optional<AppPlatform> of(HttpServletRequest request) {
        var platform = request.getHeader(HEADER);
        return platform == null ? Optional.empty() : parse(platform);
    }

    /** As in setting keys ({@code app.android_min_version}). */
    public String id() {
        return id;
    }

    /** The app on it, where a browser's name would be ({@code 아이폰 앱}). */
    public String appName() {
        return appName;
    }

    /** As administrators read it. */
    public String label() {
        return label;
    }
}
