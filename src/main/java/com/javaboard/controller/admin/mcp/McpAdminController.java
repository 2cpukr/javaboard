package com.javaboard.controller.admin.mcp;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mcp.McpAdminService;
import com.javaboard.service.mcp.McpConnectionsAdmin;
import com.javaboard.service.member.LogPersonalViewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The MCP screen's changes: which boards AI apps may read and write on, and ending a member's AI app connection. */
@AdminMenu(McpAdminService.MENU)
@RestController
@RequestMapping("/api/admin/mcp")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Validated
public class McpAdminController {

    /**
     * {@code open}: ids of the boards AI apps may read; every other board is closed to them. {@code writable}: those
     * they may also write on (one not open is left out).
     */
    public record BoardsRequest(@NotNull @Size(max = 10000) List<@NotNull Long> open,
                                @NotNull @Size(max = 10000) List<@NotNull Long> writable) {
    }

    private final McpAdminService mcp;
    private final McpConnectionsAdmin connections;
    private final LogPersonalViewService personal;

    public McpAdminController(McpAdminService mcp, McpConnectionsAdmin connections, LogPersonalViewService personal) {
        this.mcp = mcp;
        this.connections = connections;
        this.personal = personal;
    }

    @PutMapping(value = "/boards", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public List<McpAdminService.BoardRow> updateBoards(@Valid @RequestBody BoardsRequest request) {
        return mcp.updateBoards(request.open(), request.writable());
    }

    /** Ends a member's AI app connection (the app must be allowed again). */
    @DeleteMapping("/connections/{id}")
    public ResponseEntity<Void> endConnection(@PathVariable Long id) {
        connections.end(id);
        return ResponseEntity.noContent().build();
    }

    /** "개인정보 보기" on a connection: its member's nickname whole, audited and limited. */
    @PostMapping(value = "/connections/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    public LogPersonal connectionPersonal(@PathVariable Long id) {
        return personal.show("mcp-connections", id, connections::personal);
    }

    /** "개인정보 보기" on the month's calls of a member or a visitor address: the nickname or the IP whole. */
    @PostMapping(value = "/calls/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    public LogPersonal callerPersonal(@PathVariable Long id) {
        return personal.show(McpAdminService.MENU, id, mcp::callerPersonal);
    }
}
