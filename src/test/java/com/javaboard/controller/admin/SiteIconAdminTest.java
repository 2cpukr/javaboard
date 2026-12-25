package com.javaboard.controller.admin;

import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.banner.BannerFolderUse;
import com.javaboard.service.settings.sharepicture.SharePicture;
import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 사이트 설정 > 사이트 아이콘: the administrator uploads the site icon (redrawn as a 192px PNG), every page links it
 * instead of the bundled one; there is no "back to the bundled icon" (the tests reset the setting). Usernames start with "siteicon-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteIconAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Icon!pass1";
    private static final String ADMIN = "siteicon-admin";
    private static final String API = "/api/admin/settings/site-icon";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SiteIcon siteIcon;

    @Autowired
    private SiteIconStore store;

    @Autowired
    private List<BannerFolderUse> folderUses;

    @BeforeAll
    void seed() {
        var admin = userRepository.save(new User(ADMIN, passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(admin, AdminRole.ADMIN)));
    }

    @AfterEach
    void bundledIcon() throws Exception {
        sendJson("PUT", "/api/admin/settings", ADMIN, PASSWORD,
                "{\"settingKey\":\"site.icon\",\"settingValue\":\"\",\"valueType\":\"STRING\"}");
    }

    private static byte[] picture(int width, int height) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void anUploadedIconReplacesTheBundledOneOnEveryPage() throws Exception {
        assertThat(get(browser(), "/").body()).contains("/site-ui/icons/favicon-32");

        var uploaded = uploadFile(API, ADMIN, PASSWORD, "logo.png", "image/png", picture(300, 150));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(200);
        String url = JsonPath.read(uploaded.body(), "$.url");
        assertThat(url).matches("/site-icons/[0-9a-f]{32}\\.png");
        assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", SiteIcon.KEY);

        var served = send(request(url));
        assertThat(served.statusCode()).isEqualTo(200);
        assertThat(served.headers().firstValue("Content-Type")).hasValue("image/png");

        var home = get(browser(), "/").body();
        assertThat(home).contains("rel=\"icon\" type=\"image/png\" href=\"" + url + "\"", "rel=\"apple-touch-icon\" href=\"" + url + "\"")
                .doesNotContain("/site-ui/icons/favicon-32");
        assertThat(get(browser(), "/admin/login").body()).contains(url);

        // A new upload gets a new name, and the old file goes.
        var second = uploadFile(API, ADMIN, PASSWORD, "logo.png", "image/png", picture(64, 64));
        String secondUrl = JsonPath.read(second.body(), "$.url");
        assertThat(secondUrl).isNotEqualTo(url);
        assertThat(send(request(url)).statusCode()).isEqualTo(404);

        // No way back to the bundled icon from the card.
        assertThat(sendJson("DELETE", API, ADMIN, PASSWORD, "").statusCode()).isIn(404, 405);
        assertThat(send(request(secondUrl)).statusCode()).isEqualTo(200);
    }

    /** 새로 설치하면서 DB만 옮기고 data 폴더를 옮기지 않은 사이트: 깨진 그림 대신 기본 아이콘. */
    @Test
    void aLostIconFileGivesTheBundledIcon() throws Exception {
        var uploaded = uploadFile(API, ADMIN, PASSWORD, "logo.png", "image/png", picture(64, 64));
        String url = JsonPath.read(uploaded.body(), "$.url");
        assertThat(get(browser(), "/").body()).contains(url);
        store.delete(url.substring(SiteIconStore.URL_PREFIX.length()));
        siteIcon.evict();

        assertThat(get(browser(), "/").body()).contains("/site-ui/icons/favicon-32").doesNotContain(url);
        assertThat(get(browser(), "/admin/login").body()).contains("/site-ui/icons/favicon-32").doesNotContain(url);
        var settings = send(request("/admin/settings", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body();
        assertThat(settings).containsPattern("id=\"site-icon-preview\" src=\"/site-ui/icons/favicon-192").doesNotContain(url);

        var again = uploadFile(API, ADMIN, PASSWORD, "logo.png", "image/png", picture(64, 64));
        assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
        assertThat(get(browser(), "/").body()).contains(JsonPath.<String>read(again.body(), "$.url"));
    }

    /** The icon is in the banner folder, whose nightly cleanup removes what no {@link BannerFolderUse} names. */
    @Test
    void theNightlyBannerCleanupKeepsTheIcon() throws Exception {
        var uploaded = uploadFile(API, ADMIN, PASSWORD, "logo.png", "image/png", picture(64, 64));
        String name = JsonPath.<String>read(uploaded.body(), "$.url").substring(SiteIconStore.URL_PREFIX.length());
        assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(name));
    }

    /** 사이트 공유 그림: 1200x630 JPEG로 다시 그려 첫 화면의 og:image가 되고, 밤 청소에도 남음. */
    @Test
    void anUploadedSharePictureIsWhatLinkPreviewsShow() throws Exception {
        var api = "/api/admin/settings/share-picture";
        try {
            var uploaded = uploadFile(api, ADMIN, PASSWORD, "share.png", "image/png", picture(300, 300));
            assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(200);
            String url = JsonPath.read(uploaded.body(), "$.url");
            assertThat(url).matches("/site-icons/[0-9a-f]{32}\\.jpg");
            assertThat(lastAudit("SITE_SETTING_UPDATE")).containsEntry("target_id", SharePicture.KEY);
            String name = url.substring(SiteIconStore.URL_PREFIX.length());
            var drawn = ImageIO.read(store.find(name).orElseThrow().path().toFile());
            assertThat(drawn.getWidth()).isEqualTo(1200);
            assertThat(drawn.getHeight()).isEqualTo(630);
            assertThat(drawn.getRGB(5, 5)).as("white beside a square picture").isEqualTo(0xFFFFFFFF);
            assertThat(get(browser(), "/").body()).containsPattern("property=\"og:image\" content=\"http[^\"]+" + url + "\"");
            assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(name));
            assertThat(send(request(url)).headers().firstValue("Content-Type")).hasValue("image/jpeg");

            assertThat(uploadFile(api, ADMIN, PASSWORD, "x.svg", "image/svg+xml", "<svg/>".getBytes(StandardCharsets.UTF_8))
                    .statusCode()).isEqualTo(400);
        } finally {
            sendJson("PUT", "/api/admin/settings", ADMIN, PASSWORD,
                    "{\"settingKey\":\"site.share_picture\",\"settingValue\":\"\",\"valueType\":\"STRING\"}");
        }
        assertThat(get(browser(), "/").body()).contains("/site-ui/share-picture.png\"");
    }

    @Test
    void onlyPicturesAreTakenAndTheSettingCannotNameAnotherFile() throws Exception {
        var svg = uploadFile(API, ADMIN, PASSWORD, "x.svg", "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8));
        assertThat(svg.statusCode()).isEqualTo(400);
        assertThat(svg.body()).contains("PNG, JPEG, GIF, WebP 그림만 올릴 수 있습니다.");

        var typed = sendJson("PUT", "/api/admin/settings", ADMIN, PASSWORD,
                "{\"settingKey\":\"site.icon\",\"settingValue\":\"0123456789abcdef0123456789abcdef.png\",\"valueType\":\"STRING\"}");
        assertThat(typed.statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", "/api/admin/settings", ADMIN, PASSWORD,
                "{\"settingKey\":\"site.icon\",\"settingValue\":\"\",\"valueType\":\"STRING\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void theSettingsPageShowsTheIconCard() throws Exception {
        var page = send(request("/admin/settings", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body();
        assertThat(page).contains("id=\"site-icon\"", "사이트 아이콘 (파비콘)", "id=\"site-icon-file\"")
                .doesNotContain("site-icon-remove", "site-icon-state", "기본 아이콘으로");
    }
}
