package com.javaboard.support;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuLevel;
import com.javaboard.security.menu.AdminMenuRegistry;
import java.util.stream.Collectors;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base for tests that call the running server over HTTP. The database comes from
 * {@code src/test/resources/config/application.yml}: an in-memory H2 schema built by Hibernate, one per Spring
 * context, so test classes with the same configuration share a context (and its data) while a class with its own
 * properties or mock beans gets a fresh database. Use distinct usernames per test class.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // Tests sign up with example.com, which takes no mail, and never ask the real DNS (MemberEmailCheckTest).
        properties = {"javaboard.email-domain-check.enabled=false", NoLocksInReadOnly.PROPERTY})
public abstract class WebIntegrationTest {

    /** The members' sign-in page. */
    protected static final String MEMBER_LOGIN = "/login";
    /** The administrators' sign-in page. */
    protected static final String ADMIN_LOGIN = "/admin/login";

    public static final String USER_AGENT = "Javaboard-Integration-Test";
    private static final Pattern FORM_CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected AclPolicyRepository aclPolicyRepository;

    @Autowired
    private AdminMenuRegistry adminMenuRegistry;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private com.javaboard.security.admin.AdminEntrances adminEntrances;

    private TestMembers members;
    /** The settings the running test class changed; one class runs at a time in a test JVM. */
    private static TestSettings siteSettings;

    /** Members and administrators in one line ({@link TestMembers}). */
    protected TestMembers members() {
        if (members == null) {
            members = new TestMembers(applicationContext);
        }
        return members;
    }

    /**
     * Site settings this test class changes; put back after the class ({@link TestSettings}), so a class may set
     * them once for all its tests.
     */
    protected TestSettings siteSettings() {
        if (siteSettings == null) {
            siteSettings = new TestSettings(applicationContext.getBean(SiteSettingRepository.class),
                    applicationContext.getBean(SettingCache.class));
        }
        return siteSettings;
    }

    @AfterAll
    static void restoreSiteSettings() {
        if (siteSettings != null) {
            siteSettings.restore();
            siteSettings = null;
        }
    }

    /**
     * Gives an administrator view and change on every admin menu (what the V5 seed gave the administrators of the
     * time), so tests about other things are not refused by the admin menu permissions. Adds only missing rules.
     */
    protected AdminUser grantAllAdminMenus(AdminUser admin) {
        var subjectKey = String.valueOf(admin.getId());
        var existing = aclPolicyRepository.findByResourceTypeAndSubjectTypeAndSubjectKey(
                AdminMenuAccess.RESOURCE_TYPE, AclSubjectType.ADMIN, subjectKey).stream()
                .map(rule -> rule.getResourceKey() + ":" + rule.getAction()).collect(Collectors.toSet());
        for (var menu : adminMenuRegistry.grantable()) {
            for (var permission : AdminMenuLevel.MANAGE.permissions()) {
                if (!existing.contains(menu.key() + ":" + permission)) {
                    aclPolicyRepository.save(AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu.key(), permission,
                            AclSubjectType.ADMIN, subjectKey));
                }
            }
        }
        return admin;
    }

    /** An administrator (ADMIN) with every admin menu, who signs in with the password ({@link #members()} makes the others). */
    protected AdminUser menuAdmin(String username, String password) {
        return grantAllAdminMenus(members().admin(username, password, AdminRole.ADMIN));
    }

    /** Each form sign-in records LOGIN_SUCCESS; drop those so audit rows do not build up across tests. */
    @AfterEach
    void deleteLoginAudits() {
        jdbcTemplate.update("DELETE FROM security_audit_logs WHERE action = 'LOGIN_SUCCESS'");
    }

    /** The fields of the member sign-up form ({@code /register}) with the required agreements. */
    protected static Map<String, String> signUpFields(String username, String password, String nickname, String email) {
        var fields = new LinkedHashMap<String, String>();
        fields.put("username", username);
        fields.put("password", password);
        fields.put("passwordConfirm", password);
        fields.put("nickname", nickname);
        fields.put("email", email);
        fields.put("agreeTerms", "true");
        fields.put("agreeCollection", "true");
        return fields;
    }

    /** A JSON request to this server. */
    protected HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .timeout(Duration.ofSeconds(10));
    }

    /**
     * A JSON request signed in as {@code username}, or anonymous when it is null. No page takes a password on the
     * request (no HTTP Basic): the account signs in on its sign-in form first and the request carries that session
     * ({@link #sessionCookie}); a wrong password leaves it anonymous.
     */
    protected HttpRequest.Builder request(String path, String username, String password) {
        var request = request(path);
        if (username != null) {
            sessionCookie(path, username, password).ifPresent(cookie -> request.header(HttpHeaders.COOKIE, cookie));
        }
        return request;
    }

    /** What stands before {@code /admin} or {@code /api/admin} (a secret path, or empty), or null for other paths. */
    private static String adminPrefix(String path) {
        for (var area : new String[]{"/api/admin/", "/admin/", "/admin"}) {
            var at = path.indexOf(area);
            if (at >= 0 && (area.endsWith("/") || path.length() == at + area.length()
                    || "/?#".indexOf(path.charAt(at + area.length())) >= 0)) {
                return path.substring(0, at);
            }
        }
        return null;
    }

    private final Map<String, java.util.Optional<String>> sessions = new java.util.HashMap<>();

    @AfterEach
    void forgetSessions() {
        sessions.clear();
    }

    /**
     * {@code SESSION=...} of the account signed in on the admin sign-in form (a module door's own for its paths), then
     * the members' form (admin paths;
     * a member's session there is refused with 403 as before), or the other way round (other API paths); empty when it does not sign in. Kept for the rest of the test.
     */
    private java.util.Optional<String> sessionCookie(String path, String username, String password) {
        var prefix = adminPrefix(path);
        var door = adminEntrances.all().stream().map(entrance -> "/" + entrance.path())
                .filter(at -> path.equals(at) || path.startsWith(at + "/") || path.startsWith(at + "?")).findFirst();
        var forms = door.isPresent() ? java.util.List.of(door.get() + "/login", MEMBER_LOGIN)
                : prefix != null ? java.util.List.of(prefix + ADMIN_LOGIN, MEMBER_LOGIN)
                : java.util.List.of(MEMBER_LOGIN, ADMIN_LOGIN);
        return sessions.computeIfAbsent(String.join("\n", forms) + "\n" + username + "\n" + password, key -> {
            for (var form : forms) {
                try (var client = browser()) {
                    var page = get(client, form);
                    var csrf = FORM_CSRF.matcher(page.body());
                    if (page.statusCode() != 200 || !csrf.find()) {
                        continue;
                    }
                    var fields = new LinkedHashMap<String, Object>();
                    fields.put("username", username);
                    fields.put("password", password);
                    fields.put("_csrf", csrf.group(1));
                    var answer = postForm(client, form, fields);
                    var target = answer.headers().firstValue(HttpHeaders.LOCATION).orElse("");
                    if (answer.statusCode() == 302 && !target.contains(form)) {
                        var cookies = (CookieManager) client.cookieHandler().orElseThrow();
                        return cookies.getCookieStore().getCookies().stream()
                                .filter(cookie -> cookie.getName().equals("SESSION"))
                                .map(cookie -> "SESSION=" + cookie.getValue()).findFirst();
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
            return java.util.Optional.empty();
        });
    }

    /** A request for a page. */
    protected HttpRequest.Builder htmlRequest(String path) {
        return request(path).setHeader(HttpHeaders.ACCEPT, MediaType.TEXT_HTML_VALUE);
    }

    /** A JSON request with a body, signed in as {@code username} ({@link #request(String, String, String)}) and sent with a CSRF token. */
    protected HttpResponse<String> sendJson(String method, String path, String username, String password, String body)
            throws IOException, InterruptedException {
        var request = request(path, username, password).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        return send(withCsrf(request, username, password));
    }

    /** An administrator purges a withdrawn member for good, naming them by their username. */
    protected HttpResponse<String> purge(User member, String admin, String password) throws IOException, InterruptedException {
        return sendJson("POST", "/api/admin/withdrawn-members/" + member.getId() + "/purge", admin, password,
                "{\"username\":\"" + member.getUsername() + "\"}");
    }

    /** A member app API call ({@code /api/v1}): JSON, signed in with the access token when one is given. */
    protected HttpResponse<String> appCall(String method, String path, String accessToken, String body)
            throws IOException, InterruptedException {
        var request = request(path);
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (body != null) {
            request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        }
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return send(request);
    }

    /** Sends the member app's sign-up with a username and every required agreement (201 signs in at once). */
    protected HttpResponse<String> appSignUp(String username, String password, String nickname, String email)
            throws IOException, InterruptedException {
        return appCall("POST", "/api/v1/auth/register", null, """
                {"username":"%s","password":"%s","passwordConfirm":"%s","nickname":"%s","email":"%s",
                 "agreeTerms":true,"agreeCollection":true,"over14":true}""".formatted(username, password, password, nickname, email));
    }

    /** Signs in to the member app API with username and password (device name "테스트폰"). */
    protected HttpResponse<String> appSignIn(String username, String password) throws IOException, InterruptedException {
        return appCall("POST", "/api/v1/auth/login", null,
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\",\"deviceName\":\"테스트폰\"}");
    }

    /** Signs in to the member app API and returns the access token; fails unless the sign-in succeeds. */
    protected String appToken(String username, String password) throws IOException, InterruptedException {
        var response = appSignIn(username, password);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.tokens.accessToken");
    }

    /** Sends the request without cookies. */
    protected HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    /** Adds a CSRF token (cookie and header) for a request sent without other cookies than its sign-in session. */
    protected HttpRequest.Builder withCsrf(HttpRequest.Builder request, String username, String password)
            throws IOException, InterruptedException {
        var cookie = send(htmlRequest(MEMBER_LOGIN)).headers().allValues(HttpHeaders.SET_COOKIE).stream()
                .flatMap(value -> HttpCookie.parse(value).stream())
                .filter(candidate -> candidate.getName().equals("XSRF-TOKEN"))
                .findFirst().orElseThrow();
        return request.header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + cookie.getValue())
                .header("X-XSRF-TOKEN", cookie.getValue());
    }

    /** Posts one file as multipart field {@code file} (as the admin upload dialogs do), signed in and with CSRF. */
    protected HttpResponse<String> uploadFile(String path, String username, String password, String filename,
                                              String contentType, byte[] content) throws IOException, InterruptedException {
        String boundary = "----upload" + UUID.randomUUID();
        var body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename
                + "\"\r\nContent-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        var request = request(path, username, password)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        return send(withCsrf(request, username, password));
    }

    /** A client that keeps cookies, like a browser. */
    protected static HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }

    /** The XSRF-TOKEN cookie a {@link #browser()} received. */
    protected static String xsrfToken(HttpClient browser) {
        var cookies = (CookieManager) browser.cookieHandler().orElseThrow();
        return cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .findFirst().orElseThrow().getValue();
    }

    protected HttpResponse<String> get(HttpClient client, String path) throws IOException, InterruptedException {
        return client.send(htmlRequest(path).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> getJson(HttpClient client, String path) throws IOException, InterruptedException {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Opens the members' login page and submits its form; returns the answer to the submit. */
    protected HttpResponse<String> submitLogin(HttpClient client, String username, String password)
            throws IOException, InterruptedException {
        return submitLogin(client, MEMBER_LOGIN, username, password);
    }

    /** Opens a login page ({@link #MEMBER_LOGIN} or {@link #ADMIN_LOGIN}) and submits its form. */
    protected HttpResponse<String> submitLogin(HttpClient client, String loginPage, String username, String password)
            throws IOException, InterruptedException {
        var fields = new LinkedHashMap<String, String>();
        fields.put("username", username);
        fields.put("password", password);
        return submitForm(client, loginPage, loginPage, fields);
    }

    /**
     * Opens {@code pagePath} like a browser, takes the CSRF token from its form and posts the fields to
     * {@code actionPath}; returns the answer to the post (redirects are not followed).
     */
    protected HttpResponse<String> submitForm(HttpClient client, String pagePath, String actionPath,
                                              Map<String, ?> fields) throws IOException, InterruptedException {
        return postForm(client, actionPath, filledIn(client, pagePath, fields));
    }

    /**
     * Like {@link #submitForm}, but asking for JSON instead of a page, as the page's script sends a form marked
     * {@code data-in-place} (site-ui/board.js).
     */
    protected HttpResponse<String> submitInPlace(HttpClient client, String pagePath, String actionPath,
                                                 Map<String, ?> fields) throws IOException, InterruptedException {
        return client.send(formPost(request(actionPath), filledIn(client, pagePath, fields)),
                HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Opens {@code pagePath} like a browser and returns the fields with its form's CSRF token, to send with
     * {@link #postForm} later or more than once.
     */
    protected Map<String, Object> filledIn(HttpClient client, String pagePath, Map<String, ?> fields)
            throws IOException, InterruptedException {
        var page = get(client, pagePath);
        assertThat(page.statusCode()).as(pagePath).isEqualTo(200);
        var csrf = FORM_CSRF.matcher(page.body());
        assertThat(csrf.find()).as("CSRF field on " + pagePath).isTrue();
        var withToken = new LinkedHashMap<String, Object>(fields);
        withToken.put("_csrf", csrf.group(1));
        return withToken;
    }

    /**
     * Posts the fields to {@code actionPath} as a form, exactly as given: without a CSRF token unless the fields
     * carry one (a forged cross-site form looks like this). A collection value sends the field once per element, as
     * several inputs with the same name do. Redirects are not followed.
     */
    protected HttpResponse<String> postForm(HttpClient client, String actionPath, Map<String, ?> fields)
            throws IOException, InterruptedException {
        return client.send(formPost(htmlRequest(actionPath), fields), HttpResponse.BodyHandlers.ofString());
    }

    /** Like {@link #postForm(HttpClient, String, Map)}, telling the page the form was on ({@code Referer}) as a browser does. */
    protected HttpResponse<String> postForm(HttpClient client, String actionPath, Map<String, ?> fields, String pagePath)
            throws IOException, InterruptedException {
        return client.send(formPost(htmlRequest(actionPath).header(HttpHeaders.REFERER, "http://localhost:" + port + pagePath),
                fields), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpRequest formPost(HttpRequest.Builder request, Map<String, ?> fields) {
        var body = new java.util.StringJoiner("&");
        fields.forEach((name, value) -> {
            for (Object each : value instanceof java.util.Collection<?> values ? values : java.util.List.of(value)) {
                body.add(URLEncoder.encode(name, StandardCharsets.UTF_8) + '='
                        + URLEncoder.encode(String.valueOf(each), StandardCharsets.UTF_8));
            }
        });
        return request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    /** Where a redirect answer (302) points to: path, query and fragment. */
    protected static String location(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
        var location = URI.create(response.headers().firstValue(HttpHeaders.LOCATION).orElseThrow());
        return location.getPath() + (location.getQuery() != null ? "?" + location.getQuery() : "")
                + (location.getFragment() != null ? "#" + location.getFragment() : "");
    }

    /** The newest audit row of an action, from the audit table its kind is written to. */
    protected Map<String, Object> lastAudit(String action) {
        return jdbcTemplate.queryForMap("SELECT * FROM " + auditTable(AuditAction.valueOf(action))
                + " WHERE action = ? ORDER BY id DESC LIMIT 1", action);
    }

    /** The table an action's rows are written to. */
    protected static String auditTable(AuditAction action) {
        return switch (action.kind()) {
            case ADMIN -> "admin_audit_logs";
            case MEMBER -> "member_audit_logs";
            case BOARD -> "board_audit_logs";
            case SECURITY -> "security_audit_logs";
        };
    }

    /** Submits the members' login form and returns where it redirects to (path and query). */
    protected String loginRedirect(HttpClient client, String username, String password)
            throws IOException, InterruptedException {
        return location(submitLogin(client, username, password));
    }

    /** Submits the administrators' login form and returns where it redirects to (path and query). */
    protected String adminLoginRedirect(HttpClient client, String username, String password)
            throws IOException, InterruptedException {
        return location(submitLogin(client, ADMIN_LOGIN, username, password));
    }

    /** Signs an administrator in with the admin login form; fails unless it lands on the dashboard. */
    protected void login(HttpClient client, String username, String password) throws IOException, InterruptedException {
        assertThat(adminLoginRedirect(client, username, password)).isEqualTo("/admin/dashboard");
    }

    /** Signs a member in with the members' login form; fails unless it lands on the site home page. */
    protected void loginMember(HttpClient client, String username, String password) throws IOException, InterruptedException {
        assertThat(loginRedirect(client, username, password)).isEqualTo("/");
    }

    /**
     * Confirms who the signed-in member is once more with their password, which 내 정보 asks with the first change, without
     * changing anything: the password goes with a wrong email, which is refused. Fails unless the password was taken.
     */
    protected void confirmIdentity(HttpClient client, String password) throws IOException, InterruptedException {
        var answer = submitForm(client, "/my/profile", "/my/email", Map.of("email", "not-an-email", "currentPassword", password));
        assertThat(answer.statusCode()).as("password confirmation").isEqualTo(200);
        assertThat(answer.body()).as("the password is not asked again").contains("id=\"email-error\"")
                .doesNotContain("name=\"currentPassword\"");
    }

    /** Asserts an RFC 9457 problem answer and returns it for further checks. */
    protected static DocumentContext assertProblemAt(HttpResponse<String> response, int status, String path) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue(HttpHeaders.CONTENT_TYPE)).hasValueSatisfying(value ->
                assertThat(value).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE));
        var problem = JsonPath.parse(response.body());
        assertThat(problem.read("$.status", Integer.class)).isEqualTo(status);
        assertThat(problem.read("$.detail", String.class)).isNotBlank();
        assertThat(problem.read("$.instance", String.class)).isEqualTo(path);
        return problem;
    }

    protected static void assertProblem(HttpResponse<String> response, int status, String path, String detail) {
        assertThat(assertProblemAt(response, status, path).read("$.detail", String.class)).isEqualTo(detail);
    }
}
