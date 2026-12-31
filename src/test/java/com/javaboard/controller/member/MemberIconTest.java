package com.javaboard.controller.member;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.service.member.icon.MemberIconService;
import com.javaboard.service.member.icon.MemberIconResize;
import com.javaboard.service.member.icon.MemberIconSettings;
import com.javaboard.service.member.level.LevelIconStore;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nickname icons, used unless administrators switch them off (member.icon_enabled, on by default): a member
 * uploads a PNG, GIF or WebP up to the set size on the member page; the site redraws it at twice the shown height
 * (a wide, short picture on a transparent band, never wider than twice the widest width) and shows it instead of the
 * nickname on posts, comments and lists. Usernames start with "icon-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberIconTest extends BoardWebTest {

    private static final Pattern ICON = Pattern.compile("<img srcset=\"(/level-icons/[0-9a-f]{32}\\.png) 2x\" alt=\"아이콘쓴이\"");

    @Autowired

    private SettingCache settingCache;

    @Autowired
    private MemberIconSettings settings;

    @Autowired
    private LevelIconStore files;

    @Autowired
    private MemberIconService icons;

    @Autowired
    private MemberIconResize resize;

    @Autowired
    private ApplicationEventPublisher events;

    private Board board;

    @BeforeAll
    void seed() {
        members(Map.of("icon-writer", "아이콘쓴이", "icon-reader", "아이콘독자", "icon-banned", "아이콘금지회원"));
        board = board(openGroup("icon_group", "아이콘 그룹"), "icon_board", "아이콘 게시판", true);
        set(MemberIconSettings.ENABLED_KEY, "true");
    }

    private void set(String key, String value) {
        siteSettings().set(key, value);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    private HttpResponse<String> upload(byte[] picture, String type) throws Exception {
        return upload(confirmedMember("icon-writer"), picture, type);
    }

    private HttpResponse<String> upload(java.net.http.HttpClient writer, byte[] picture, String type) throws Exception {
        return submitMultipart(writer, "/my/profile", "/my/icon", Map.of(),
                List.of(new Part("file", "icon", type, picture)));
    }

    private static byte[] picture(int width, int height, String format) throws Exception {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private BufferedImage served(String url) throws Exception {
        var response = get(confirmedMember("icon-reader"), url);
        assertThat(response.statusCode()).isEqualTo(200);
        var bytes = confirmedMember("icon-reader").send(htmlRequest(url).GET().build(), HttpResponse.BodyHandlers.ofByteArray()).body();
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    @Test
    void anUploadedIconIsShownInsteadOfTheNickname() throws Exception {
        var writer = confirmedMember("icon-writer");
        long post = write(writer, board, "아이콘 글", "본문");
        var path = "/boards/icon_board/" + post;
        submitForm(writer, path, path + "/comments", Map.of("content", "아이콘 댓글"));
        var reader = confirmedMember("icon-reader");
        assertThat(page(reader, path)).doesNotContain("member-icon");

        assertThat(location(upload(picture(300, 50, "png"), "image/png"))).isEqualTo("/my/profile?saved");
        assertThat(lastAudit("MEMBER_ICON_UPDATE")).containsEntry("USER_ID", Long.valueOf(userId("icon-writer")));
        var shown = page(reader, path);
        var icon = ICON.matcher(shown);
        assertThat(icon.find()).as(shown).isTrue();
        var url = icon.group(1);
        assertThat(shown.split(Pattern.quote(url), -1)).as("the post and its comment").hasSize(3);
        assertThat(shown).contains("data-member-name=\"아이콘쓴이\"");
        assertThat(shown).as("a waiting icon has no width at first: the time after the name would jump aside")
                .doesNotContainPattern("<img srcset=[^>]*loading=");
        assertThat(page(writer, "/my/profile")).as("the row shows it").contains(icons.largeUrl(url.substring(LevelIconStore.URL_PREFIX.length())), "id=\"remove-icon\"",
                "옆으로 긴 그림(4:1)이 잘 어울립니다.").doesNotContain("닉네임 대신 보입니다");
        assertThat(page(reader, path)).as("a press on the card's picture or letter leads to its form")
                .containsPattern("<a href=\"/my/profile\\?edit=icon\"[^>]*>\\s*<span[^>]*>아</span>");
        assertThat(page(reader, "/boards/icon_board")).contains(url);
        // 300×50 fitted into 160×40: 160 wide, drawn on a band exactly 40 high.
        var kept = served(url);
        assertThat(kept.getHeight()).isEqualTo(40);
        assertThat(kept.getWidth()).isEqualTo(160);

        // The large one stands in the writer's own profile card instead of the first letter, on every page; nobody else's.
        var large = largeIcon(page(writer, path));
        assertThat(large).isNotEqualTo(url);
        assertThat(served(large).getWidth()).isEqualTo(240);
        assertThat(page(writer, "/my/profile").split(Pattern.quote(large), -1)).as("the card, and the row of 내 정보").hasSize(3);
        assertThat(page(reader, path)).doesNotContain(large, "profile-icon");

        // A tall picture is as high as the band and narrower.
        upload(picture(100, 200, "gif"), "image/gif");
        var newer = ICON.matcher(page(reader, path));
        assertThat(newer.find()).isTrue();
        assertThat(newer.group(1)).isNotEqualTo(url);
        assertThat(get(reader, url).statusCode()).as("the old file is gone").isEqualTo(404);
        var tall = served(newer.group(1));
        assertThat(tall.getHeight()).isEqualTo(40);
        assertThat(tall.getWidth()).isEqualTo(20);
        assertThat(get(reader, large).statusCode()).as("the old large file is gone").isEqualTo(404);
        var tallLarge = largeIcon(page(writer, path));
        assertThat(served(tallLarge).getHeight()).isEqualTo(120);

        var removed = submitForm(writer, "/my/profile", "/my/icon/delete", Map.of());
        assertThat(location(removed)).isEqualTo("/my/profile?saved");
        assertThat(page(reader, path)).doesNotContain("member-icon").contains("아이콘쓴이");
        assertThat(get(reader, newer.group(1)).statusCode()).isEqualTo(404);
        assertThat(get(reader, tallLarge).statusCode()).isEqualTo(404);
        assertThat(page(writer, "/my/profile")).doesNotContain("id=\"remove-icon\"", "profile-icon");
    }

    /** A written name fills its picture: a wide one is drawn 14px high in the 20px place, a very long one only as wide as allowed. */
    @Test
    void aWidePictureIsDrawnAsHighAsANicknameInLetters() throws Exception {
        try {
            assertThat(drawn(300, 100)).as("3:1").containsExactly(84, 28);
            assertThat(drawn(250, 100)).as("2.5:1, the first wide one").containsExactly(70, 28);
            assertThat(drawn(230, 100)).as("not wide: the whole height").containsExactly(92, 40);
            assertThat(drawn(1000, 100)).as("10:1: no wider than 80px, so lower").containsExactly(160, 16);
        } finally {
            submitForm(confirmedMember("icon-writer"), "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    /** Uploads a picture of this size: the width of its small file, always 40 high, and how many of its rows are drawn on. */
    private int[] drawn(int width, int height) throws Exception {
        upload(picture(width, height, "png"), "image/png");
        var small = served(icons.url(Long.valueOf(userId("icon-writer"))));
        assertThat(small.getHeight()).isEqualTo(40);
        int middle = small.getWidth() / 2;
        int rows = (int) IntStream.range(0, 40).filter(y -> small.getRGB(middle, y) >>> 24 > 127).count();
        return new int[] {small.getWidth(), rows};
    }

    /** Icons uploaded earlier follow the size set now, from their large picture, without their members uploading again. */
    @Test
    void iconsUploadedEarlierFollowAChangedSize() throws Exception {
        var writer = Long.valueOf(userId("icon-writer"));
        try {
            assertThat(drawn(300, 100)).containsExactly(84, 28);
            var first = icons.url(writer);
            assertThat(resize.resizeAll()).as("they have that size already").isZero();
            assertThat(icons.url(writer)).isEqualTo(first);

            set(MemberIconSettings.HEIGHT_KEY, "30");
            assertThat(resize.resizeAll()).isEqualTo(1);
            var higher = served(icons.url(writer));
            assertThat(List.of(higher.getWidth(), higher.getHeight())).as("30px high, its wide picture 21px").containsExactly(126, 60);
            assertThat(get(confirmedMember("icon-reader"), first).statusCode()).as("the old file is gone").isEqualTo(404);
            assertThat(served(largeIcon(page(confirmedMember("icon-writer"), "/my/profile"))).getWidth()).isEqualTo(240);

            set(MemberIconSettings.MAX_WIDTH_KEY, "50");
            assertThat(resize.resizeAll()).isEqualTo(1);
            assertThat(served(icons.url(writer)).getWidth()).isEqualTo(100);

            // Saved on the settings screen, it is done by itself, in the background.
            siteSettings().set(MemberIconSettings.HEIGHT_KEY, "20");
            siteSettings().set(MemberIconSettings.MAX_WIDTH_KEY, "80");
            events.publishEvent(new SiteSettingChangedEvent(MemberIconSettings.HEIGHT_KEY));
            var before = icons.url(writer);
            long until = System.nanoTime() + 10_000_000_000L;
            while (before.equals(icons.url(writer)) && System.nanoTime() < until) {
                Thread.sleep(50);
            }
            var back = served(icons.url(writer));
            assertThat(List.of(back.getWidth(), back.getHeight())).containsExactly(84, 40);
        } finally {
            set(MemberIconSettings.HEIGHT_KEY, "20");
            set(MemberIconSettings.MAX_WIDTH_KEY, "80");
            submitForm(confirmedMember("icon-writer"), "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    /** An icon shown with a white margin, from before margins were cut off, loses it without being uploaded again, and only once. */
    @Test
    void anIconKeptWithAMarginLosesIt() throws Exception {
        var writer = Long.valueOf(userId("icon-writer"));
        try {
            upload(picture(300, 100, "png"), "image/png");
            var name = icons.url(writer).substring(LevelIconStore.URL_PREFIX.length());
            var kept = new BufferedImage(240, 60, BufferedImage.TYPE_INT_RGB);
            var graphics = kept.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, 240, 60);
            graphics.setColor(Color.BLACK);
            graphics.fillRect(30, 5, 180, 50);
            graphics.dispose();
            ImageIO.write(kept, "png", files.find(LevelIconStore.nameBeside(name)).orElseThrow().path().toFile());
            assertThat(resize.resizeAll()).isEqualTo(1);
            var large = served(icons.largeUrlOf(icons.url(writer)));
            assertThat(List.of(large.getWidth(), large.getHeight())).as("the picture itself is kept as it was").containsExactly(240, 60);
            assertThat(served(icons.url(writer)).getWidth()).as("3.6:1, 14px high").isEqualTo(101);
            assertThat(resize.resizeAll()).isZero();
        } finally {
            submitForm(confirmedMember("icon-writer"), "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    /** An icon from before large pictures were kept is drawn from its small one, without the band around it, and only once. */
    @Test
    void anIconWithoutALargePictureIsDrawnFromTheSmallOne() throws Exception {
        var writer = Long.valueOf(userId("icon-writer"));
        try {
            upload(picture(1000, 100, "png"), "image/png");
            var small = icons.url(writer);
            files.delete(LevelIconStore.nameBeside(small.substring(LevelIconStore.URL_PREFIX.length())));
            assertThat(resize.resizeAll()).isEqualTo(1);
            var drawn = served(icons.url(writer));
            assertThat(List.of(drawn.getWidth(), drawn.getHeight())).containsExactly(160, 40);
            assertThat(served(icons.largeUrlOf(icons.url(writer))).getHeight()).as("without the band").isEqualTo(16);
            assertThat(resize.resizeAll()).isZero();
        } finally {
            submitForm(confirmedMember("icon-writer"), "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    /** An icon from before large pictures were kept shows as it is until another is uploaded. */
    @Test
    void anIconWithoutALargePictureShowsTheSmallOne() throws Exception {
        var writer = confirmedMember("icon-writer");
        upload(picture(300, 50, "png"), "image/png");
        try {
            var small = icons.url(Long.valueOf(userId("icon-writer")));
            assertThat(largeIcon(page(writer, "/my/profile"))).isNotEqualTo(small);
            files.delete(largeIcon(page(writer, "/my/profile")).substring(LevelIconStore.URL_PREFIX.length()));
            assertThat(largeIcon(page(writer, "/my/profile"))).isEqualTo(small);
        } finally {
            submitForm(writer, "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    private static String largeIcon(String page) {
        var icon = Pattern.compile("<img src=\"([^\"]+)\" alt=\"\" class=\"profile-icon").matcher(page);
        assertThat(icon.find()).isTrue();
        return icon.group(1);
    }

    /** A phone's photo is taken as it is and made small; nobody is asked for the password over a picture. */
    @Test
    void aPhonePhotoIsMadeSmallWithoutAskingForThePassword() throws Exception {
        var client = browser();
        loginMember(client, "icon-reader", PASSWORD);
        assertThat(page(client, "/my/profile?edit=icon")).contains("id=\"save-icon\"").doesNotContain("id=\"icon-password\"");
        try {
            assertThat(location(upload(client, picture(4032, 3024, "jpg"), "image/jpeg"))).isEqualTo("/my/profile?saved");
            var page = page(client, "/my/profile");
            assertThat(served(largeIcon(page)).getWidth()).isEqualTo(160);
            var kept = served(icons.url(Long.valueOf(userId("icon-reader"))));
            assertThat(kept.getHeight()).isEqualTo(40);
            assertThat(kept.getWidth()).isEqualTo(53);
        } finally {
            submitForm(client, "/my/profile", "/my/icon/delete", Map.of());
        }
    }

    @Test
    void whatIsNoPictureIsRefusedInItsRow() throws Exception {
        // The refusal comes back on the member page of the same browser (session).
        var writer = confirmedMember("icon-writer");
        assertThat(location(upload(writer, "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(), "image/png")))
                .isEqualTo("/my/profile?edit=icon");
        assertThat(page(writer, "/my/profile?edit=icon")).contains("PNG, JPEG, GIF, WebP 그림만 올릴 수 있습니다.");
        assertThat(page(writer, "/my/profile?edit=icon")).as("shown once").doesNotContain("id=\"icon-error\"");
    }

    /** A member an administrator took icons away from: the page says so and the server takes no picture. */
    @Test
    void aBannedMemberMayNotUploadAnIcon() throws Exception {
        long banned = Long.parseLong(userId("icon-banned"));
        var member = confirmedMember("icon-banned");
        assertThat(location(upload(member, picture(40, 20, "png"), "image/png"))).isEqualTo("/my/profile?saved");
        icons.ban(banned, true);
        try {
            assertThat(page(member, "/my/profile")).contains("관리자가 아이콘 사용을 막았습니다.")
                    .doesNotContain("id=\"row-icon\"", "profile-icon");
            assertThat(location(submitMultipart(member, "/my/profile", "/my/icon", Map.of(),
                    List.of(new Part("file", "icon", "image/png", picture(40, 20, "png")))))).isEqualTo("/my/profile?edit=icon");
            assertThat(icons.url(banned)).isNull();
        } finally {
            icons.ban(banned, false);
        }
        assertThat(page(member, "/my/profile")).contains("id=\"row-icon\"").doesNotContain("막았습니다");
        assertThat(location(upload(member, picture(40, 20, "png"), "image/png"))).isEqualTo("/my/profile?saved");
        submitForm(member, "/my/profile", "/my/icon/delete", Map.of());
    }

    @Test
    void aNewSiteStartsWithIconsOn() {
        assertThat(settings.siteSettings()).filteredOn(setting -> setting.key().equals(MemberIconSettings.ENABLED_KEY))
                .extracting(SiteSettingDefinition::defaultValue).containsExactly("true");
    }

    @Test
    void nothingIsUsedWhileIconsAreOff() throws Exception {
        upload(picture(40, 20, "png"), "image/png");
        long post = write(confirmedMember("icon-writer"), board, "꺼진 아이콘 글", "본문");
        assertThat(page(confirmedMember("icon-reader"), "/boards/icon_board/" + post)).contains("member-icon");
        set(MemberIconSettings.ENABLED_KEY, "false");
        try {
            assertThat(page(confirmedMember("icon-reader"), "/boards/icon_board/" + post)).doesNotContain("member-icon");
            assertThat(page(confirmedMember("icon-writer"), "/my/profile")).doesNotContain("id=\"row-icon\"", "profile-icon", "edit=icon", "/site-ui/my-icon")
                    .contains("id=\"my-username\"");
            assertThat(upload(picture(40, 20, "png"), "image/png").statusCode()).isEqualTo(404);
        } finally {
            set(MemberIconSettings.ENABLED_KEY, "true");
            submitForm(confirmedMember("icon-writer"), "/my/profile", "/my/icon/delete", Map.of());
        }
    }
}
