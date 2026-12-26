package com.javaboard.service.agentview;

import com.javaboard.config.WarmUp;
import com.javaboard.domain.ratelimit.AgentKind;
import com.javaboard.service.ratelimit.RequestAgent;
import com.javaboard.service.visitor.OldBrowser;
import com.javaboard.service.visitor.SearchBot;
import com.javaboard.service.visitor.VisitorAgent;

/** What to think of before blocking a User-Agent: its name, its address, or neither. */
final class AgentAdvice {

    private static final int MAX_NAME = 40;

    private AgentAdvice() {
    }

    /**
     * @param isBlocked a bot rule blocks it already
     * @param oneSource nearly all of it comes from one address
     */
    static String of(String userAgent, boolean isBlocked, boolean oneSource) {
        if (userAgent.equals(WarmUp.USER_AGENT)) {
            return "이 서버가 켜질 때 스스로 보내는 요청입니다. 막지 마세요.";
        }
        var sender = RequestAgent.of(userAgent);
        if (sender.kind() == AgentKind.BROWSER) {
            var old = OldBrowser.sign(userAgent);
            if (old.isPresent()) {
                return isBlocked ? null : "요즘 거의 쓰지 않는 브라우저라 프로그램이 지어낸 이름일 수 있습니다. IP를 눌러 기록을 보고, "
                        + "막으려면 봇 차단에 오래된 이름(" + old.get() + ")만 넣거나 그 IP를 막으세요.";
            }
            return "많은 사람이 함께 쓰는 브라우저 이름입니다. 이름으로 막으면 보통 방문자도 막힙니다. "
                    + "요청이 유난히 많은 IP가 있으면 눌러서 기록을 보고 그 IP만 막으세요.";
        }
        if (sender.kind() == AgentKind.ROBOT && SearchBot.isSearchEngine(sender.name())) {
            return "검색 로봇입니다. 막으면 검색에서 빠질 수 있습니다.";
        }
        if (isBlocked) {
            return null;
        }
        if (userAgent.isEmpty()) {
            return oneSource ? "거의 IP 하나에서 옵니다. 막으려면 IP 차단이 낫습니다."
                    : "이름을 밝히지 않은 요청입니다. 봇 차단에서 'User-Agent가 없는 요청'을 막을 수 있습니다.";
        }
        var name = name(userAgent);
        if (sender.kind() == AgentKind.ROBOT) {
            return "로봇은 IP를 바꿔 가며 올 수 있습니다. 막으려면 IP보다 봇 차단에 이름(" + name + ")을 넣는 편이 낫습니다.";
        }
        if (oneSource) {
            return "거의 IP 하나에서 옵니다. 막으려면 IP 차단이 낫습니다. 이름(" + name + ")으로 막으면 같은 프로그램을 쓰는 다른 곳도 막힙니다.";
        }
        return "여러 IP에서 옵니다. 막으려면 봇 차단에 이름(" + name + ")을 넣는 편이 낫습니다. 같은 프로그램을 쓰는 다른 곳도 함께 막힙니다.";
    }

    private static String name(String userAgent) {
        var robot = VisitorAgent.robotName(userAgent);
        return robot.isEmpty() ? VisitorAgent.product(userAgent, MAX_NAME) : robot;
    }
}
