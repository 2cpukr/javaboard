package com.javaboard.controller.admin.logo;

import com.javaboard.repository.logo.SiteLogoRepository;
import com.javaboard.service.banner.BannerFolderUse;
import com.javaboard.service.logo.SiteLogos;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import com.javaboard.support.TestPictures;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import javax.imageio.ImageIO;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 로고 관리: logos with a period each take the place of the site's own in the header while it is their time, and the site's
 * own comes back after it. Usernames start with "sitelogo-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteLogoAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Logo!pass1";
    private static final String ADMIN = "sitelogo-admin";
    private static final String API = "/api/admin/site-logos";
    private static final String PAGE = "/admin/site-logos";

    @Autowired
    private SiteLogoRepository logos;

    @Autowired
    private SiteLogos siteLogos;

    @Autowired
    private SiteIconStore pictures;

    @Autowired
    private List<BannerFolderUse> folderUses;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(menuAdmin(ADMIN, PASSWORD));
    }

    @AfterEach
    void removeLogos() {
        logos.deleteAll();
    }

    private HttpResponse<String> upload(byte[] picture) throws Exception {
        return uploadFile(API + "/images", ADMIN, PASSWORD, "logo.png", "image/png", picture);
    }

    private String picture() throws Exception {
        var uploaded = upload(TestPictures.png(300, 60));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
        return JsonPath.read(uploaded.body(), "$.imageFile");
    }

    private static String logo(String name, String picture, String startsAt, String endsAt, boolean active) {
        return """
                {"name":"%s","imageFile":"%s","startsAt":"%s","endsAt":"%s","active":%s}"""
                .formatted(name, picture, startsAt, endsAt, active);
    }

    private long add(String name, String picture, String startsAt, String endsAt, boolean active) throws Exception {
        var created = sendJson("POST", API, ADMIN, PASSWORD, logo(name, picture, startsAt, endsAt, active));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return JsonPath.parse(created.body()).read("$.id", Long.class);
    }

    private String home() throws Exception {
        String body = get(browser(), "/").body();
        return body.substring(body.indexOf("<header"), body.indexOf("</header>"));
    }

    @Test
    void theHeaderShowsTheLogoWhosePeriodItIsAndThenTheSitesOwnAgain() throws Exception {
        assertThat(home()).doesNotContain("/site-icons/").contains("</span>");
        String autumn = picture();
        String newYear = picture();
        add("지난 추석", picture(), "2020-09-20T00:00", "2020-10-01T00:00", true);
        add("먼 설날", picture(), "2099-02-01T00:00", "2099-02-10T00:00", true);
        add("꺼 둔 것", picture(), "", "", false);
        assertThat(siteLogos.url()).isNull();

        long season = add("가을", autumn, "", "", true);
        assertThat(home()).contains("src=\"/site-icons/" + autumn + "\" alt=\"");
        // Of two at once the one that started later.
        long holiday = add("새해", newYear, "2020-01-01T00:00", "2099-01-01T00:00", true);
        assertThat(lastAudit("SITE_LOGO_CREATE")).containsEntry("target_id", String.valueOf(holiday));
        assertThat(home()).contains("/site-icons/" + newYear).doesNotContain(autumn);

        // Its end comes: the season's again; that one is switched off: the site's own.
        assertThat(sendJson("PUT", API + "/" + holiday, ADMIN, PASSWORD,
                logo("새해", newYear, "2020-01-01T00:00", "2021-01-01T00:00", true)).statusCode()).isEqualTo(200);
        assertThat(lastAudit("SITE_LOGO_UPDATE")).containsEntry("target_id", String.valueOf(holiday));
        assertThat(home()).contains("/site-icons/" + autumn);
        assertThat(sendJson("PUT", API + "/" + season + "/on", ADMIN, PASSWORD, "{\"on\":false}").statusCode()).isEqualTo(204);
        assertThat(lastAudit("SITE_LOGO_UPDATE")).extracting("detail").asString().contains("active=false");
        assertThat(home()).doesNotContain("/site-icons/");

        assertThat(sendJson("DELETE", API + "/" + season, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("SITE_LOGO_DELETE")).containsEntry("target_id", String.valueOf(season));
        assertThat(sendJson("DELETE", API + "/" + season, ADMIN, PASSWORD, "").statusCode()).isEqualTo(404);
    }

    @Test
    void theListTellsWhichOneShowsAndEndsWithTheSitesOwn() throws Exception {
        var browser = browser();
        login(browser, ADMIN, PASSWORD);
        assertThat(get(browser, PAGE).body()).contains("기본 로고", "다른 로고가 없을 때");

        String picture = picture();
        add("끝난 로고", picture, "2020-01-01T00:00", "2020-02-01T00:00", true);
        add("앞날 로고", picture, "2099-01-01T00:00", "", true);
        add("덮은 로고", picture, "2021-01-01T00:00", "", true);
        add("덮인 로고", picture, "", "", true);
        assertThat(get(browser, PAGE).body())
                .satisfies(inOrder("덮인 로고", "다른 로고에 가려짐", "덮은 로고", "앞날 로고", "끝난 로고", "id=\"own-logo\""));
    }

    @Test
    void aPictureIsRedrawnForTheHeaderAndKeptWhileALogoUsesIt() throws Exception {
        var uploaded = upload(TestPictures.png(2000, 1000)).body();
        var drawn = ImageIO.read(pictures.find(JsonPath.read(uploaded, "$.imageFile")).orElseThrow().path().toFile());
        assertThat(List.of(drawn.getWidth(), drawn.getHeight())).containsExactly(336, 168);
        String large = JsonPath.read(uploaded, "$.url");
        assertThat(send(request(large)).statusCode()).isEqualTo(200);

        String used = picture();
        add("쓰는 그림", used, "", "", true);
        assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(used));

        // Nothing but pictures, whatever it is called.
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
        assertThat(upload(svg).statusCode()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(upload(new byte[0]).statusCode()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    /** A phone's own picture is drawn on phone widths only, kept from the cleanup, and the PC's again once it is taken away. */
    @Test
    void aPhoneShowsItsOwnPictureOrElseThePcs() throws Exception {
        String pc = picture();
        String phone = picture();
        String both = """
                {"name":"휴대폰 따로","imageFile":"%s","phoneImageFile":"%s"}""".formatted(pc, phone);
        var created = sendJson("POST", API, ADMIN, PASSWORD, both);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(JsonPath.<String>read(created.body(), "$.phoneImageUrl")).isEqualTo("/site-icons/" + phone);
        long id = JsonPath.parse(created.body()).read("$.id", Long.class);
        assertThat(home()).contains("media=\"(max-width: 639px)\" srcset=\"/site-icons/" + phone + "\"",
                "src=\"/site-icons/" + pc + "\" alt=\"");
        assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(pc, phone));

        // Its file is gone: the PC's picture, not a broken one.
        pictures.delete(phone);
        assertThat(home()).contains(pc).doesNotContain("<source", phone);
        assertThat(sendJson("PUT", API + "/" + id, ADMIN, PASSWORD, both).statusCode()).isEqualTo(400);

        assertThat(sendJson("PUT", API + "/" + id, ADMIN, PASSWORD, logo("휴대폰 따로", pc, "", "", true)).statusCode()).isEqualTo(200);
        assertThat(logos.findById(id).orElseThrow().getPhoneImageFile()).isNull();
        assertThat(home()).contains(pc).doesNotContain("<source");
    }

    /** The picture uploaded for the site's own logo shows while no other does, and without it the one in the site's code. */
    @Test
    void theSitesOwnLogoHasAPictureOfItsOwnUntilItIsTakenAway() throws Exception {
        String pc = picture();
        String phone = picture();
        String own = "{\"imageFile\":\"%s\",\"phoneImageFile\":\"%s\"}";
        var browser = browser();
        login(browser, ADMIN, PASSWORD);
        assertThat(get(browser, PAGE).body()).contains("id=\"edit-own-logo\"").doesNotContain("id=\"copy-own-logo\"");

        var saved = sendJson("PUT", API + "/own", ADMIN, PASSWORD, own.formatted(pc, phone));
        assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
        assertThat(JsonPath.<String>read(saved.body(), "$.phoneImageUrl")).isEqualTo("/site-icons/" + phone);
        assertThat(lastAudit("SITE_LOGO_UPDATE")).containsEntry("target_id", "own");
        assertThat(home()).contains("srcset=\"/site-icons/" + phone + "\"", "src=\"/site-icons/" + pc + "\" alt=\"");
        assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(pc, phone));
        assertThat(get(browser, PAGE).body()).contains("id=\"copy-own-logo\"").doesNotContain("class=\"logo-row\"");

        // Any other logo comes before it, also one without a start; saved again it is still one.
        String always = picture();
        long other = add("늘 켠 로고", always, "", "", true);
        assertThat(sendJson("PUT", API + "/own", ADMIN, PASSWORD, "{\"imageFile\":\"%s\"}".formatted(pc)).statusCode()).isEqualTo(200);
        assertThat(logos.count()).isEqualTo(2);
        assertThat(home()).contains(always).doesNotContain(pc);
        assertThat(sendJson("DELETE", API + "/" + other, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(home()).contains(pc).doesNotContain("<source");

        // It is no logo of the list: not switched off or deleted by its number.
        long id = logos.findByOwnTrueOrderById().getFirst().getId();
        assertThat(sendJson("PUT", API + "/" + id + "/on", ADMIN, PASSWORD, "{\"on\":false}").statusCode()).isEqualTo(404);
        assertThat(sendJson("DELETE", API + "/" + id, ADMIN, PASSWORD, "").statusCode()).isEqualTo(404);

        for (var wrong : List.of("{\"phoneImageFile\":\"%s\"}".formatted(phone), "{\"imageFile\":\"../logo.png\"}",
                "{\"imageFile\":\"0123456789abcdef0123456789abcdef.png\"}")) {
            assertThat(sendJson("PUT", API + "/own", ADMIN, PASSWORD, wrong).statusCode()).as(wrong).isEqualTo(400);
        }
        assertThat(sendJson("PUT", API + "/own", ADMIN, PASSWORD, "{}").statusCode()).isEqualTo(200);
        assertThat(lastAudit("SITE_LOGO_UPDATE")).extracting("detail").asString().contains("picture=false");
        assertThat(logos.count()).isZero();
        assertThat(home()).doesNotContain("/site-icons/");
    }

    /** The database was moved without {@code data/}: the site's own logo instead of a broken picture. */
    @Test
    void aLogoWithoutItsPictureCountsAsNone() throws Exception {
        String lost = picture();
        add("잃은 그림", lost, "", "", true);
        assertThat(home()).contains(lost);
        pictures.delete(lost);
        assertThat(home()).doesNotContain("/site-icons/");
    }

    @Test
    void whatIsMissingOrWrongIsRefused() throws Exception {
        String picture = picture();
        for (var body : List.of(logo(" ", picture, "", "", true), logo("그림 없음", "../logo.png", "", "", true),
                logo("없는 그림", "0123456789abcdef0123456789abcdef.png", "", "", true),
                """
                        {"name":"휴대폰 그림 이름","imageFile":"%s","phoneImageFile":"../logo.png"}""".formatted(picture),
                logo("거꾸로", picture, "2027-02-10T00:00", "2027-02-01T00:00", true))) {
            assertThat(sendJson("POST", API, ADMIN, PASSWORD, body).statusCode()).as(body).isEqualTo(400);
        }
        assertThat(logos.count()).isZero();
    }
}
