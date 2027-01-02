package com.javaboard.support;

import com.javaboard.support.SiteAddresses.Address;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.net.http.HttpRequest.BodyPublishers;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every address of the application asked for by a visitor who is not signed in (with a CSRF token, so only the access
 * rules answer): it asks to sign in, unless it is on the list of open ones here. A new screen or API is covered
 * without a change; one that visitors may open is added to the list on purpose, a site repository's own in
 * {@link #alsoOpen()}.
 */
public abstract class VisitorAccessTestSupport extends WebIntegrationTest {

    /** Open to visitors: what stands before the first path variable, or the whole path; the method when only that one is open. */
    private static final List<String> OPEN = List.of(
            // Pages everyone reads; what a board shows is decided by its permissions (SecretArticleTest, MemberLevelBoardTest).
            "GET /", "GET /recent", "GET /popular", "GET /search", "GET /links", "GET /links/{day:\\d{4}-\\d{2}-\\d{2}}", "GET /attendance", "GET /games", "GET /games/snail", "GET /games/sutda", "GET /games/vote", "GET /games/vote/photos/{id}", "GET /legal/", "GET /legal/points",
            "GET /report-policy", "GET /site-footer", "GET /robots.txt", "GET /ads.txt", "GET /app-ads.txt", "GET /llms.txt", "GET /healthz",
            // What visitors may open, for search engines (SitemapTest).
            "GET /sitemap.xml", "GET /sitemap-boards.xml", "GET /sitemap-posts-{file:\\d{1,9}}.xml",
            "GET /boards/{code}", "GET /boards/{code}/{id}", "GET /boards/{code}/images/{imageId}",
            "GET /boards/{code}/images/{imageId}/original",
            "GET /boards/{code}/{id}/comment-images/{imageId}", "GET /boards/{code}/{id}/comment-images/{imageId}/original",
            "GET /boards/{code}/{id}/copy",
            "GET /boards/{code}/{id}/files/{fileId}", "GET /boards/{code}/{id}/files/{fileId}/image",
            "GET /boards/{code}/{id}/files/{fileId}/original", "GET /boards/{code}/{id}/link-detail", "GET /boards/{code}/{id}/seller-counts",
            // Fetching a post ahead of the click, and the page's report that it is shown now.
            "GET /prefetch-rules/", "POST /boards/{code}/{id}/seen",
            // A member's 내 글 모음 while they keep it open (PostCollectionSecurityTest).
            "GET /moum/{key}", "GET /moum/{key}/{articleId:\\d+}", "GET /moum/images/{imageId}",
            "GET /moum/theme",
            // 사이트 모음 while the site has them on, and the newest posts beside one (SiteCollectionSecurityTest).
            "GET /latest", "GET /site-collections", "GET /site-collections/{key}",
            // 상담 문의: visitors write, and find their own with the password they gave.
            "GET /boards/{code}/contact", "POST /boards/{code}/contact", "GET /boards/{code}/contact/mine",
            "POST /boards/{code}/contact/mine", "GET /boards/{code}/contact/mine/{id}/edit",
            "POST /boards/{code}/contact/mine/{id}/edit", "POST /boards/{code}/contact/mine/{id}/delete",
            // Pictures, banners and popup notices.
            "GET /site-images/", "GET /site-icons/", "GET /level-icons/", "GET /popup-images/",
            "GET /site-ui/admin-theme.css", "GET /go/", "POST /go/seen", "POST /go/link", "GET /popups/", "POST /popups/",
            // Signing in and up, and finding an account.
            "GET /login", "GET /admin/login", "GET /login/social/link", "POST /login/social/link", "POST /login/social/cancel",
            "GET /register", "POST /register", "GET /register/social", "POST /register/social",
            "GET /register/social/member", "POST /register/social/member", "GET /verify-email",
            "POST /verify-email", "GET /find-id", "POST /find-id", "GET /find-password", "POST /find-password",
            "GET /reset-password", "POST /reset-password", "GET /challenge", "POST /challenge", "GET /app/social/",
            // Connecting a new SNS account: the mailed link is the proof (SocialConnectSecurityTest).
            "GET /connect-sns", "POST /connect-sns",
            // The check before signing up in the app: only Cloudflare's widget and a ticket (AppHumanCheckSecurityTest).
            "GET /challenge/app", "POST /challenge/app",
            // The empty web editor the app opens in a web view: no member, no board, nothing to read or save.
            "GET /app/editor",
            // Linking an SNS account from the app: the ticket is the proof (AppSocialLinkSecurityTest).
            "POST /app/social/{provider}/link",
            // Mailings: the sealed token in the address is the proof.
            "GET /marketing/", "POST /marketing/", "GET /notice/",
            // AI apps: the addresses check the token themselves (McpMemberTest).
            "GET /.well-known/", "GET /mcp/", "POST /mcp/", "DELETE /mcp/", "GET /oauth/authorize", "POST /oauth/token",
            "POST /oauth/register",
            // Resend and Brevo report mails that came back: each report proves itself (MailWebhookSecurityTest).
            "POST /webhooks/mail/",
            // Naver and Kakao report members who ended the connection there: each notice proves itself (SocialDisconnectSecurityTest).
            "POST /webhooks/social/",
            // The member app.
            "GET /api/v1/app", "GET /api/v1/home", "GET /api/v1/recent", "GET /api/v1/search", "GET /api/v1/search/popular", "GET /api/v1/attendance",
            "GET /api/v1/games", "GET /api/v1/games/snail", "GET /api/v1/games/vote", "GET /api/v1/games/vote/photos/{id}", "GET /api/v1/banners", "GET /api/v1/popups", "GET /api/v1/points/policy",
            "GET /api/v1/members/", "GET /api/v1/auth/register", "POST /api/v1/auth/register", "POST /api/v1/auth/login",
            "POST /api/v1/auth/refresh", "POST /api/v1/auth/social/exchange", "POST /api/v1/auth/find-username",
            // An SNS account's first sign-in from the app: the ticket with its verifier is the proof (AppSocialSignupSecurityTest).
            "POST /api/v1/auth/social/signup", "POST /api/v1/auth/social/register", "POST /api/v1/auth/social/link",
            "POST /api/v1/auth/find-password", "GET /api/v1/boards", "GET /api/v1/boards/{code}",
            "GET /api/v1/boards/{code}/articles", "GET /api/v1/boards/{code}/articles/{id}",
            "GET /api/v1/boards/{code}/articles/{id}/comments", "GET /api/v1/boards/{code}/articles/{id}/link-detail",
            "GET /api/v1/boards/{code}/articles/{id}/seller-counts", "GET /api/v1/boards/{code}/images/{imageId}",
            "GET /api/v1/boards/{code}/{id}/comment-images/{imageId}", "GET /api/v1/boards/{code}/{id}/files/{fileId}",
            "GET /api/v1/boards/{code}/{id}/files/{fileId}/image", "GET /api/v1/boards/{code}/{id}/files/{fileId}/original");

    @Autowired
    private ApplicationContext context;

    /** What a site repository opens to visitors beside the core's addresses, as "GET /path". */
    protected List<String> alsoOpen() {
        return List.of();
    }

    @Test
    void onlyTheListedAddressesOpenWithoutSigningIn() throws Exception {
        var unexpected = new TreeSet<String>();
        for (var address : SiteAddresses.all(context)) {
            if (!listed(address) && !asksToSignIn(address)) {
                unexpected.add(address.toString());
            }
        }
        assertThat(unexpected).as("open to a visitor but not on the list").isEmpty();
    }

    private boolean listed(Address address) {
        var name = address.toString();
        return alsoOpen().contains(name) || open(address);
    }

    /** Whether the core opens the address to a visitor who is not signed in. */
    public static boolean open(Address address) {
        var name = address.toString();
        return OPEN.stream().anyMatch(open -> name.equals(open)
                || !open.equals("GET /") && open.endsWith("/") && name.startsWith(open));
    }

    /** 401 for an API; a page goes to a sign-in page. */
    private boolean asksToSignIn(Address address) throws Exception {
        var request = address.api() ? request(address.path()) : htmlRequest(address.path());
        boolean read = address.method().equals("GET");
        request.header(HttpHeaders.CONTENT_TYPE, address.api() ? MediaType.APPLICATION_JSON_VALUE : MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .method(address.method(), read ? BodyPublishers.noBody() : BodyPublishers.ofString(address.api() ? "{}" : ""));
        var answer = send(read ? request : withCsrf(request, null, null));
        if (address.api()) {
            return answer.statusCode() == 401;
        }
        var target = answer.headers().firstValue(HttpHeaders.LOCATION).orElse("");
        return answer.statusCode() == 302 && target.matches("(https?://[^/]+)?(/admin)?/login(\\?next=.*)?");
    }
}
