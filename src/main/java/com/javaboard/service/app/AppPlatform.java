package com.javaboard.service.app;

import java.util.Arrays;
import java.util.Optional;

/** The phone systems the member app is released for; each has its own versions, since the stores release apart. */
public enum AppPlatform {
    ANDROID("android", "안드로이드"),
    IOS("ios", "iOS");

    private final String id;
    private final String label;

    AppPlatform(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** The platform an app says it runs on ({@code android}, {@code ios}); empty when missing or unknown. */
    public static Optional<AppPlatform> parse(String text) {
        return Arrays.stream(values()).filter(platform -> platform.id.equalsIgnoreCase(text)).findFirst();
    }

    /** As in setting keys ({@code app.android_min_version}). */
    public String id() {
        return id;
    }

    /** As administrators read it. */
    public String label() {
        return label;
    }
}
