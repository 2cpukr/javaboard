package com.javaboard.security.admin;

import com.javaboard.security.AdminArea;
import com.javaboard.security.menu.AdminMenuRegistry;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The module doors to the admin area ({@link AdminEntrance} beans) and which one a request came in by. The plain
 * {@code /admin} door shows every menu no door owns; a module door shows only its own menus. Permissions do not change:
 * every admin page and API still checks the administrator's menu permissions, so a door only decides where a menu opens.
 */
@Component
public class AdminEntrances {

    /** The request attribute holding the {@link AdminEntrance} a page was reached by. */
    static final String ATTRIBUTE = AdminEntrances.class.getName();
    private static final Pattern PATH = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
    private static final Pattern PREFIX = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*-");

    private final List<AdminEntrance> entrances;
    private final AdminMenuRegistry menus;

    public AdminEntrances(List<AdminEntrance> entrances, AdminMenuRegistry menus) {
        var paths = new HashSet<String>();
        var prefixes = new HashSet<String>();
        for (var entrance : entrances) {
            if (!PATH.matcher(entrance.path()).matches() || entrance.path().equals("admin")
                    || entrance.path().equals("api") || !paths.add(entrance.path())) {
                throw new IllegalStateException("관리자 입구 주소가 올바르지 않거나 겹칩니다: " + entrance.path());
            }
            if (!PREFIX.matcher(entrance.menuPrefix()).matches() || !prefixes.add(entrance.menuPrefix())) {
                throw new IllegalStateException("관리자 입구 메뉴 키 앞부분이 올바르지 않거나 겹칩니다: " + entrance.menuPrefix());
            }
        }
        this.entrances = List.copyOf(entrances);
        this.menus = menus;
    }

    public boolean any() {
        return !entrances.isEmpty();
    }

    public List<AdminEntrance> all() {
        return entrances;
    }

    /** The door whose address {@code path} (decoded, without the context path) is or is under. */
    Optional<AdminEntrance> at(String path) {
        return entrances.stream().filter(entrance -> {
            var door = "/" + entrance.path();
            return path.equals(door) || path.startsWith(door + "/");
        }).findFirst();
    }

    /** The door that owns a menu key (or an admin page segment such as {@code shop-images}); empty for the plain door. */
    public Optional<AdminEntrance> owner(String key) {
        return entrances.stream().filter(entrance -> key.startsWith(entrance.menuPrefix())).findFirst();
    }

    /** The door the current request came in by; empty for the plain {@code /admin} door and outside requests. */
    public Optional<AdminEntrance> current() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? of(attributes.getRequest()) : Optional.empty();
    }

    /** The door {@code request} came in by; empty for the plain {@code /admin} door and pages that are not the admin's. */
    public static Optional<AdminEntrance> of(HttpServletRequest request) {
        return request.getAttribute(ATTRIBUTE) instanceof AdminEntrance entrance ? Optional.of(entrance) : Optional.empty();
    }

    /** Whether a menu belongs in the sidebar of the door: its own menus at a module door, the rest at {@code /admin}. */
    public boolean shows(Optional<AdminEntrance> door, String menuKey) {
        var owner = owner(menuKey);
        return door.isPresent() ? owner.equals(door) : owner.isEmpty();
    }

    /**
     * Where an admin page segment ({@code /admin/<segment>...}) belongs when reached by {@code door}: true when it must
     * open at another door. Pages of no menu (sign-in, second step) and menus open to every administrator open at any
     * door.
     */
    boolean elsewhere(Optional<AdminEntrance> door, String segment) {
        var owner = owner(segment);
        if (owner.isPresent()) {
            return !owner.equals(door);
        }
        return door.isPresent() && menus.find(segment).isPresent() && !menus.openToEveryAdmin(segment);
    }

    /** The first segment after {@code /admin/}, or empty for other paths. */
    static String segment(String path) {
        if (!path.startsWith("/admin/")) {
            return "";
        }
        var rest = path.substring("/admin/".length());
        int end = rest.indexOf('/');
        return end < 0 ? rest : rest.substring(0, end);
    }

    /**
     * An admin address ({@code /admin...} after the context path) as reached by the current door: under the door's own
     * address when it opens there, else unchanged. Addresses that are not admin pages are left alone.
     */
    String atDoor(String url, String context, Optional<AdminEntrance> door) {
        if (door.isEmpty() || url == null || !url.startsWith(context + "/admin")) {
            return url;
        }
        int at = context.length();
        int end = url.length();
        for (char stop : new char[]{'?', '#'}) {
            int found = url.indexOf(stop, at);
            if (found >= 0 && found < end) {
                end = found;
            }
        }
        var path = url.substring(at, end);
        if (!path.equals("/admin") && !path.startsWith("/admin/") || !AdminArea.contains(path)
                || elsewhere(door, segment(path))) {
            return url;
        }
        return url.substring(0, at) + "/" + door.get().path() + url.substring(at + "/admin".length());
    }

    /** Whether the request that ended in an error (its error dispatch) was for the admin area, and from where it may be reached. */
    public boolean failedInAdminArea(HttpServletRequest error, AdminAccess access) {
        if (!(error.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri)
                || !uri.startsWith(error.getContextPath() + access.prefix() + "/") || !access.allows(error.getRemoteAddr())) {
            return false;
        }
        return adminArea(uri.substring(error.getContextPath().length() + access.prefix().length()));
    }

    /** The admin area with the module doors' addresses. */
    boolean adminArea(String path) {
        return AdminArea.contains(path) || at(path).isPresent();
    }

    /** A link or redirect on a page reached by {@code door}: at that door when it opens there, then with the secret path. */
    public String address(AdminAccess access, String url, String context, String serverName, Optional<AdminEntrance> door) {
        return access.secret(atDoor(url, context, door), context, serverName, this::adminArea);
    }
}
