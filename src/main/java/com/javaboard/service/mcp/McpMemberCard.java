package com.javaboard.service.mcp;

import com.javaboard.service.settings.DisplayTime;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * What a member sees and chooses about AI apps (마이페이지 "AI 앱(MCP)" and the app's screen): whether their posts and
 * comments are kept away from AI apps, the address to connect one with and the AI apps they allowed. Nothing while
 * administrators keep the MCP connector closed to visitors and members alike.
 */
@Service
public class McpMemberCard {

    /** One allowed AI app as the card lists it; {@code write}: it may write posts and comments, too. */
    public record App(Long id, String name, String connectedAt, String lastUsedAt, boolean write) {
    }

    /**
     * {@code apps} only when members may connect AI apps (their list is read only then); {@code memberUrl}: the
     * address to put in an AI app's connector settings.
     */
    public record Card(
            @Schema(description = "내 글·댓글을 AI 앱에 보이지 않기") boolean hidden,
            @Schema(description = "회원이 AI 앱을 연결할 수 있는지(아니면 주소와 목록을 보이지 않음)") boolean apps,
            @Schema(description = "연결된 AI 앱, 최근에 쓴 것부터(시각은 서비스 시간대 표시용 글자)") List<App> connected,
            @Schema(description = "AI 앱의 커넥터(MCP 서버) 추가 화면에 넣는 주소") String memberUrl,
            @Schema(description = "연결할 때 글·댓글 쓰기도 허락할 수 있는지(connected의 write)") boolean writing) {
    }

    private final McpSettings settings;
    private final McpHiddenMembers hidden;
    private final McpAuthorizationService authorization;
    private final McpAddresses addresses;
    private final DisplayTime displayTime;

    public McpMemberCard(McpSettings settings, McpHiddenMembers hidden, McpAuthorizationService authorization,
                         McpAddresses addresses, DisplayTime displayTime) {
        this.settings = settings;
        this.hidden = hidden;
        this.authorization = authorization;
        this.addresses = addresses;
        this.displayTime = displayTime;
    }

    /** The member's card, or empty while the connector is closed to everyone. */
    public Optional<Card> of(Long userId, HttpServletRequest request) {
        boolean members = settings.memberEnabled();
        if (!members && !settings.guestEnabled()) {
            return Optional.empty();
        }
        var connected = members ? authorization.connections(userId).stream()
                .map(app -> new App(app.id(), app.appName(), displayTime.format(app.connectedAt()),
                        displayTime.format(app.lastUsedAt()), app.write() && settings.memberWriteEnabled())).toList() : List.<App>of();
        return Optional.of(new Card(hidden.choice(userId), members, connected,
                addresses.of(request, McpAddresses.MEMBER_PATH), settings.memberWriteEnabled()));
    }
}
