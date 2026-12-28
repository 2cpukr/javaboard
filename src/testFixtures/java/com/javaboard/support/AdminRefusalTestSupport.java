package com.javaboard.support;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.SiteAddresses.Address;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every admin address of the application asked for by someone signed in who may not use it (with a CSRF token, so only
 * the access rules answer): a member, a dismissed administrator, and an administrator without any menu are refused with
 * 403. A new admin screen or API is covered without a change, so it needs no such test of its own; visitors who are not
 * signed in are {@link VisitorAccessTestSupport}'s. A site repository extends it too. Usernames start with "refused-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AdminRefusalTestSupport extends WebIntegrationTest {

    private static final String PASSWORD = "Refused!pass1";

    /** Signing in as an administrator: the page and its second step (OTP, GitHub). */
    private static final List<String> SIGN_IN = List.of("GET /admin/login", "GET /admin/login/otp",
            "POST /admin/login/otp", "GET /admin/login/otp-setup", "POST /admin/login/otp-setup", "POST /admin/login/github",
            "GET /admin/login/github/callback");

    /** What every administrator has without a menu: the dashboard, the pins of their own sidebar and their own second sign-in step. */
    private static final List<String> EVERY_ADMINISTRATOR = List.of("GET /admin", "GET /admin/",
            "GET /admin/dashboard", "GET /admin/otp", "POST /admin/otp", "POST /admin/otp/disable", "POST /admin/otp/github",
            "POST /admin/otp/github/confirm", "PUT /api/admin/menu-pins/{groupId}");

    /**
     * Whether it is allowed depends on what is asked about, so the service refuses it ({@code BoardAdminTest},
     * {@code AdminMenuGranterTest}).
     */
    private static final List<String> CHECKED_BY_SERVICE = List.of("/api/admin/acl/", "/api/admin/users/{id}/menu-permissions");

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminUserRepository administrators;

    @BeforeAll
    void seedTheRefused() {
        members().member("refused-member", PASSWORD, "거절될회원");
        members().admin("refused-no-menu", PASSWORD, AdminRole.ADMIN);
        var dismissed = members().admin("refused-dismissed", PASSWORD, AdminRole.ADMIN);
        dismissed.setIsActive(false);
        administrators.save(dismissed);
    }

    @Test
    void membersAreRefusedEverywhereInTheAdminArea() throws Exception {
        assertThat(openTo("refused-member", SIGN_IN)).as("open to a member").isEmpty();
    }

    @Test
    void dismissedAdministratorsAreRefusedEverywhereInTheAdminArea() throws Exception {
        assertThat(openTo("refused-dismissed", SIGN_IN)).as("open to a dismissed administrator").isEmpty();
    }

    @Test
    void administratorsWithoutAMenuAreRefusedItsScreensAndApis() throws Exception {
        var allowed = Stream.concat(SIGN_IN.stream(), EVERY_ADMINISTRATOR.stream()).toList();
        assertThat(openTo("refused-no-menu", allowed).stream().filter(address -> CHECKED_BY_SERVICE.stream().noneMatch(address::contains)))
                .as("open to an administrator without its menu").isEmpty();
    }

    /** The admin addresses that answer the account with anything but 403, except the listed ones. */
    private TreeSet<String> openTo(String username, List<String> allowed) throws Exception {
        var admin = SiteAddresses.all(context).stream().filter(Address::admin).toList();
        assertThat(admin).hasSizeGreaterThan(200);
        var open = new TreeSet<String>();
        for (var address : admin) {
            if (!allowed.contains(address.toString())) {
                int status = status(username, address);
                if (status != 403) {
                    open.add(address + " (" + status + ")");
                }
            }
        }
        return open;
    }

    /** A page sends whoever is not signed in as an administrator to the admin sign-in page: refused like a 403. */
    private static int refusal(HttpResponse<String> answer, Address address) {
        var toSignIn = !address.api() && answer.statusCode() == 302 && location(answer).split("\\?")[0].equals(ADMIN_LOGIN);
        return toSignIn ? 403 : answer.statusCode();
    }

    private int status(String username, Address address) throws Exception {
        var request = request(address.path(), username, PASSWORD);
        if (!address.api()) {
            request.setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE);
        }
        if (address.method().equals("GET")) {
            return refusal(send(request.GET()), address);
        }
        request.header(HttpHeaders.CONTENT_TYPE, address.api() ? MediaType.APPLICATION_JSON_VALUE
                        : MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .method(address.method(), BodyPublishers.ofString(address.api() ? "{}" : ""));
        int status = refusal(send(withCsrf(request, username, PASSWORD)), address);
        // An address that takes a file is not found by a JSON request, before any access rule of the menus.
        return status == 415 ? uploadFile(address.path(), username, PASSWORD, "a.png", MediaType.IMAGE_PNG_VALUE,
                new byte[]{1}).statusCode() : status;
    }
}
