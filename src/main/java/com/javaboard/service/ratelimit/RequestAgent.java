package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.dto.common.HiddenCharacters;
import com.javaboard.service.member.signin.UserAgentSummary;
import com.javaboard.service.visitor.SearchBot;
import com.javaboard.service.visitor.VisitorAgent;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a request says it was sent by, short enough for a list: "프로그램 (python-requests)", "검색 로봇 (구글봇)",
 * "Chrome · Windows". The User-Agent itself is kept apart ({@link RequestSender}).
 *
 * @param name the program's, robot's or browser's name; empty when it does not say
 */
public record RequestAgent(AgentKind kind, String name) {

    static final int MAX_NAME = 40;
    private static final String BROWSER_START = "Mozilla/";
    private static final Pattern CALLS_ITSELF_ROBOT = Pattern.compile("(?:bot|crawler|spider|externalhit)$");

    public static RequestAgent of(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return new RequestAgent(AgentKind.PROGRAM, "");
        }
        var known = SearchBot.of(userAgent);
        if (known != SearchBot.OTHER) {
            return new RequestAgent(AgentKind.ROBOT, known.label());
        }
        var robot = VisitorAgent.robotName(userAgent);
        if (!robot.isEmpty()) {
            return new RequestAgent(CALLS_ITSELF_ROBOT.matcher(robot.toLowerCase(Locale.ROOT)).find()
                    ? AgentKind.ROBOT : AgentKind.PROGRAM, HiddenCharacters.shown(robot, MAX_NAME));
        }
        if (userAgent.startsWith(BROWSER_START) || userAgent.contains("dart:io")) {
            return new RequestAgent(AgentKind.BROWSER, UserAgentSummary.of(userAgent));
        }
        return new RequestAgent(AgentKind.PROGRAM, VisitorAgent.product(userAgent, MAX_NAME));
    }

    /** One for all of {@code agents} (at least one) that sent requests from an address: several browsers, or the first. */
    public static RequestAgent together(List<RequestAgent> agents) {
        var first = agents.getFirst();
        if (agents.stream().filter(agent -> agent.kind() == AgentKind.BROWSER).count() > 1) {
            return new RequestAgent(AgentKind.BROWSERS, "");
        }
        return agents.size() == 1 ? first : new RequestAgent(first.kind(), (first.name() + " 등").strip());
    }

    /** What to think of the name, for a screen with room for a sentence; {@code null} for a browser. */
    public String trust() {
        if (kind == AgentKind.BROWSER) {
            return null;
        }
        var caution = caution(kind, name);
        return kind == AgentKind.BROWSERS ? caution
                : (caution == null ? "" : caution + ". ") + "스스로 밝힌 이름이라 거짓일 수도 있습니다";
    }

    /** For a screen about this one alone: "브라우저 (Chrome · Windows)", or as the records show it. */
    public String described() {
        var text = text(kind, name);
        return kind == AgentKind.BROWSER ? "브라우저 (" + text + ")" : text;
    }

    /** As the records show it; {@code null} for a record from before this was kept. */
    public static String text(AgentKind kind, String name) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case PROGRAM -> "프로그램 (" + (name.isEmpty() ? "이름 없음" : name) + ")";
            case ROBOT -> (SearchBot.isSearchEngine(name) ? "검색 로봇 (" : "로봇 (") + name + ")";
            case BROWSER -> name;
            case BROWSERS -> "브라우저 여러 가지";
        };
    }

    /** What to think of before blocking the address, or {@code null}. */
    public static String caution(AgentKind kind, String name) {
        if (kind == AgentKind.BROWSERS) {
            return "회사·학교처럼 여럿이 함께 쓰는 IP일 수 있음";
        }
        return kind == AgentKind.ROBOT && SearchBot.isSearchEngine(name) ? "차단하면 검색에서 빠질 수 있음" : null;
    }
}
