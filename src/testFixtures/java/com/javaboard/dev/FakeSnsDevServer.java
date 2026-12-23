package com.javaboard.dev;

import com.javaboard.JavaboardApplication;
import com.javaboard.support.FakeSocialServer;

/**
 * Starts the app like {@code bootRun}, with an interactive {@link FakeSocialServer} standing in for Naver, Kakao,
 * Google and Apple, so the SNS buttons show and can be tried without real keys: {@code ./gradlew bootRunFakeSns}.
 * The fake listens on 127.0.0.1 port {@code JAVABOARD_FAKE_SNS_PORT} (default 8089) and signs anyone in as whoever
 * they type, so it refuses to start with the prod profile. It lives in the test fixtures and is never packaged.
 */
public final class FakeSnsDevServer {

    private FakeSnsDevServer() {
    }

    public static void main(String[] args) {
        var profiles = System.getenv().getOrDefault("SPRING_PROFILES_ACTIVE", "")
                + "," + System.getProperty("spring.profiles.active", "");
        if (profiles.contains("prod")) {
            throw new IllegalStateException("The fake SNS server is for development only; it never runs with the prod profile.");
        }
        int port = Integer.parseInt(System.getenv().getOrDefault("JAVABOARD_FAKE_SNS_PORT", "8089"));
        var fake = FakeSocialServer.interactive(port);
        // System properties outrank .env and environment variables, so these replace any real SNS keys.
        fake.properties().forEach(System::setProperty);
        // Made-up people have made-up emails.
        System.setProperty("javaboard.email-domain-check.enabled", "false");
        System.out.println("Fake SNS server (development only): " + fake.baseUrl());
        JavaboardApplication.main(args);
    }
}
