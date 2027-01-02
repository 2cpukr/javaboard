package com.javaboard.service.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.service.acl.AclResourceEntry;
import com.javaboard.service.acl.AclResourceRef;
import com.javaboard.service.acl.AclResourceType;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Permissions on a board ({@code BOARD} + id); while it has none of its own, its group's apply. */
@Component
class BoardAclType implements AclResourceType {

    private final BoardDirectory directory;

    BoardAclType(BoardDirectory directory) {
        this.directory = directory;
    }

    @Override
    public String type() {
        return BoardAcl.BOARD;
    }

    @Override
    public String label() {
        return "게시판";
    }

    /** Boards in display order (by group, then their own order), each under its group. */
    @Override
    public List<AclResourceEntry> entries() {
        return directory.all().stream().map(board -> new AclResourceEntry(String.valueOf(board.id()),
                board.name(), BoardAcl.group(board.groupId()), board.open())).toList();
    }

    @Override
    public String adminMenu() {
        return BoardAdminService.MENU;
    }

    @Override
    public List<AclPermission> permissions() {
        return BoardAcl.PERMISSIONS;
    }

    @Override
    public boolean exists(String key) {
        return BoardAcl.id(key).flatMap(directory::byId).isPresent();
    }

    @Override
    public Optional<AclResourceRef> parentOf(String key) {
        return Optional.ofNullable(parentsOf(List.of(key)).get(key));
    }

    /** From the boards kept in memory ({@link BoardDirectory}), no query while they are kept. */
    @Override
    public Map<String, AclResourceRef> parentsOf(Collection<String> keys) {
        var parents = new HashMap<String, AclResourceRef>();
        for (var key : keys) {
            BoardAcl.id(key).flatMap(directory::byId)
                    .ifPresent(board -> parents.put(key, BoardAcl.group(board.groupId())));
        }
        return parents;
    }
}
