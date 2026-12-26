package com.javaboard.dto.admin;

import com.javaboard.security.menu.AdminMenuLevel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * An administrator's level on each admin menu, by menu key; a menu left out is NONE. {@code menuGranter}: whether they
 * may give other administrators menu permissions; left out = as it is, and only super administrators may send it.
 */
public record AdminMenuPermissionsRequest(@NotNull @Size(max = 200) Map<String, @NotNull AdminMenuLevel> menus,
                                          Boolean menuGranter) {
}
