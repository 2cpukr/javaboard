package com.javaboard.controller.admin.decoration;

import com.javaboard.repository.decoration.SiteDecorationRepository;
import com.javaboard.service.banner.BannerFolderUse;
import com.javaboard.service.decoration.SiteDecorations;
import com.javaboard.service.decoration.SiteDecorationsChangedEvent;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import com.javaboard.support.TestPictures;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.util.List;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 명절 장식: pictures behind the header and beside the content of every site page while it is their time. Usernames start
 * with "sitedeco-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SiteDecorationAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "Deco!pass1";
    private static final String ADMIN = "sitedeco-admin";
    private static final String API = "/api/admin/site-decorations";
    private static final String PAGE = "/admin/site-decorations";
    private static final String PHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1";

    @Autowired
    private SiteDecorationRepository decorations;

    @Autowired
    private SiteDecorations siteDecorations;

    @Autowired
    private SiteIconStore pictures;

    @Autowired
    private List<BannerFolderUse> folderUses;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(menuAdmin(ADMIN, PASSWORD));
    }

    @AfterEach
    void removeDecorations() {
        decorations.deleteAll();
        siteDecorations.onChanged(new SiteDecorationsChangedEvent()); // Removed behind its back.
    }

    private String picture(String place, int width, int height) throws Exception {
        var uploaded = uploadFile(API + "/images/" + place, ADMIN, PASSWORD, "deco.png", "image/png", TestPictures.png(width, height));
        assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
        return JsonPath.read(uploaded.body(), "$.imageFile");
    }

    private static String decoration(String name, String pictures, String startsAt, String endsAt, boolean active) {
        return """
                {"name":"%s",%s,"startsAt":"%s","endsAt":"%s","active":%s}""".formatted(name, pictures, startsAt, endsAt, active);
    }

    private static String at(String place, String picture) {
        return "\"" + place + "Image\":\"" + picture + "\"";
    }

    private long add(String body) throws Exception {
        var created = sendJson("POST", API, ADMIN, PASSWORD, body);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return JsonPath.parse(created.body()).read("$.id", Long.class);
    }

    private String page(String path) throws Exception {
        return get(browser(), path).body();
    }

    @Test
    void everyPageShowsThePicturesWhilePeriodAndSwitchAllow() throws Exception {
        assertThat(page("/")).doesNotContain("top-picture", "side-pictures", "site-ui/decoration");
        String top = picture("TOP", 1920, 200);
        String phone = picture("TOP_PHONE", 390, 48);
        String left = picture("SIDE", 110, 300);
        add(decoration("먼 설날", at("top", picture("TOP", 100, 10)), "2099-01-01T00:00", "", true));
        long now = add(decoration("설날", at("top", top) + "," + at("topPhone", phone) + "," + at("left", left), "2020-01-01T00:00", "2099-01-01T00:00", true));
        assertThat(lastAudit("SITE_DECORATION_CREATE")).containsEntry("target_id", String.valueOf(now));

        for (var path : List.of("/", "/login")) {
            assertThat(page(path)).as(path).satisfies(inOrder("id=\"site-header\"", "top-picture", phone, top, "site-ui/decoration",
                    "side-pictures", "is-left", left, "<main")).doesNotContain("is-right");
        }
        // A phone has no room beside the content, so it is not sent those.
        assertThat(send(request("/").header("Accept", "text/html").setHeader("User-Agent", PHONE)).body()).contains(phone).doesNotContain("side-pictures", left);

        assertThat(sendJson("PUT", API + "/" + now + "/on", ADMIN, PASSWORD, "{\"on\":false}").statusCode()).isEqualTo(204);
        assertThat(lastAudit("SITE_DECORATION_UPDATE")).extracting("detail").asString().contains("active=false");
        assertThat(page("/")).doesNotContain("top-picture", "side-pictures");

        // Only beside the content: nothing for the header.
        assertThat(sendJson("PUT", API + "/" + now, ADMIN, PASSWORD, decoration("설날", at("right", left) + ",\"leftDown\":5", "", "", true)).statusCode()).isEqualTo(200);
        assertThat(page("/")).contains("is-right").doesNotContain("is-left", "top-picture", "site-ui/decoration", "data-down");

        // Where an administrator put it; the place of a picture it does not have is not kept.
        assertThat(sendJson("PUT", API + "/" + now, ADMIN, PASSWORD, decoration("설날", at("right", left) + ",\"rightDown\":40,\"rightAcross\":-25", "", "", true)).body())
                .contains("\"rightAcross\":-25").contains("\"leftDown\":null");
        assertThat(page("/")).contains("data-down=\"40\" data-across=\"-25\"", "site-ui/decoration");
        assertThat(sendJson("PUT", API + "/" + now, ADMIN, PASSWORD, decoration("설날", at("right", left) + ",\"rightDown\":-1", "", "", true)).statusCode()).isEqualTo(400);
        assertThat(sendJson("PUT", API + "/" + now, ADMIN, PASSWORD, decoration("설날", at("right", left), "", "2021-01-01T00:00", true)).statusCode()).isEqualTo(200);
        assertThat(page("/")).doesNotContain("side-pictures");

        assertThat(sendJson("DELETE", API + "/" + now, ADMIN, PASSWORD, "").statusCode()).isEqualTo(204);
        assertThat(lastAudit("SITE_DECORATION_DELETE")).containsEntry("target_id", String.valueOf(now));
        assertThat(sendJson("DELETE", API + "/" + now, ADMIN, PASSWORD, "").statusCode()).isEqualTo(404);
    }

    @Test
    void theListTellsWhichOneShows() throws Exception {
        var browser = browser();
        login(browser, ADMIN, PASSWORD);
        assertThat(get(browser, PAGE).body()).contains("등록한 장식이 없습니다.");
        String side = at("left", picture("SIDE", 50, 50));
        add(decoration("끝난 장식", side, "2020-01-01T00:00", "2020-02-01T00:00", true));
        add(decoration("앞날 장식", side, "2099-01-01T00:00", "", true));
        add(decoration("덮은 장식", side, "2021-01-01T00:00", "", true));
        add(decoration("덮인 장식", side, "", "", true));
        assertThat(get(browser, PAGE).body()).satisfies(inOrder("덮인 장식", "다른 장식에 가려짐", "덮은 장식", "앞날 장식", "끝난 장식"))
                .doesNotContain("등록한 장식이 없습니다.");
    }

    @Test
    void aPictureIsRedrawnForItsPlaceKeptWhileUsedAndLeftOutWhenLost() throws Exception {
        String top = picture("TOP", 5760, 480);
        var drawn = ImageIO.read(pictures.find(top).orElseThrow().path().toFile());
        assertThat(List.of(drawn.getWidth(), drawn.getHeight())).containsExactly(2880, 240);
        String side = picture("SIDE", 800, 800);
        var beside = ImageIO.read(pictures.find(side).orElseThrow().path().toFile());
        assertThat(List.of(beside.getWidth(), beside.getHeight())).containsExactly(400, 400);

        add(decoration("쓰는 그림", at("top", top) + "," + at("right", side), "", "", true));
        assertThat(folderUses).anySatisfy(use -> assertThat(use.namesInUse()).contains(top, side));
        // The database was moved without data/: no broken picture.
        pictures.delete(top);
        assertThat(page("/")).contains(side).doesNotContain(top, "top-picture");
    }

    @Test
    void whatIsMissingOrWrongIsRefused() throws Exception {
        String top = at("top", picture("TOP", 100, 10));
        for (var body : List.of(decoration(" ", top, "", "", true), decoration("그림 없음", at("top", ""), "", "", true),
                decoration("휴대폰만", at("topPhone", picture("TOP_PHONE", 100, 10)), "", "", true),
                decoration("밖의 파일", at("left", "../deco.png"), "", "", true),
                decoration("없는 그림", at("left", "0123456789abcdef0123456789abcdef.png"), "", "", true),
                decoration("거꾸로", top, "2027-02-10T00:00", "2027-02-01T00:00", true))) {
            assertThat(sendJson("POST", API, ADMIN, PASSWORD, body).statusCode()).as(body).isEqualTo(400);
        }
        assertThat(decorations.count()).isZero();
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(uploadFile(API + "/images/SIDE", ADMIN, PASSWORD, "a.png", "image/png", svg).statusCode()).isEqualTo(400);
        assertThat(uploadFile(API + "/images/CEILING", ADMIN, PASSWORD, "a.png", "image/png", TestPictures.png(9, 9)).statusCode()).isEqualTo(400);
    }
}
