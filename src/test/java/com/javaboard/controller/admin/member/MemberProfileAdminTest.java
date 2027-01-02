package com.javaboard.controller.admin.member;

import com.jayway.jsonpath.JsonPath;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.MemberBioRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

/** The admin member dialog's profile part: editing the profile text and signature, removing the nickname icon. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberProfileAdminTest extends WebIntegrationTest {

    private static final String ADMIN = "profile-edit-admin";
    private static final String PASSWORD = "Pr0file!pass";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private UserProfileRepository profiles;
    @Autowired private MemberBioRepository bios;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;

    private Long memberId;

    @BeforeAll
    void seed() throws Exception {
        grantAllAdminMenus(admins.save(new AdminUser(users.save(new User(ADMIN, encoder.encode(PASSWORD))), AdminRole.ADMIN)));
        var created = sendJson("POST", "/api/admin/members", ADMIN, PASSWORD, """
                {"username":"profile-spammer","password":"Spam!pass1","email":"profile-spam@example.com","nickname":"프로필홍보"}""");
        assertThat(created.statusCode()).isEqualTo(201);
        memberId = JsonPath.parse(created.body()).read("$.id", Long.class);
        var bio = new MemberBio(memberId);
        bio.change("안녕하세요.\n상품권 최저가 판매", null, true);
        bio.changeSignature("좋은 하루 ▶ 상품권 문의");
        bios.save(bio);
        jdbc.update("UPDATE user_profiles SET bio_shown = TRUE, signature_shown = TRUE, icon_file = ? WHERE user_id = ?",
                "0123456789abcdef0123456789abcdef.png", memberId);
    }

    @Test
    void anAdministratorRemovesPartsOfTheProfileAndTheIconAndOnlyTheChangedPartsAreAudited() throws Exception {
        var view = send(request("/api/admin/members/" + memberId + "/profile", ADMIN, PASSWORD));
        assertThat(view.statusCode()).isEqualTo(200);
        assertThat(JsonPath.parse(view.body()).read("$.bio", String.class)).isEqualTo("안녕하세요.\n상품권 최저가 판매");
        assertThat(JsonPath.parse(view.body()).read("$.signature", String.class)).isEqualTo("좋은 하루 ▶ 상품권 문의");
        assertThat(JsonPath.parse(view.body()).read("$.iconUrl", String.class)).endsWith("0123456789abcdef0123456789abcdef.png");

        var edited = sendJson("PUT", "/api/admin/members/" + memberId + "/profile", ADMIN, PASSWORD,
                "{\"bio\":\"안녕하세요.\",\"signature\":null,\"removeIcon\":true}");
        assertThat(edited.statusCode()).isEqualTo(200);
        var bio = bios.findById(memberId).orElseThrow();
        assertThat(bio.getContent()).isEqualTo("안녕하세요.");
        assertThat(bio.isOpen()).isTrue();
        assertThat(bio.getSignature()).isEqualTo("좋은 하루 ▶ 상품권 문의");
        assertThat(profiles.findIconFile(memberId)).isEmpty();
        assertThat(JsonPath.parse(edited.body()).read("$.iconUrl", String.class)).isNull();
        var detail = jdbc.queryForObject("SELECT detail FROM admin_audit_logs WHERE action = 'MEMBER_PROFILE_EDIT' AND target_id = ?",
                String.class, String.valueOf(memberId));
        assertThat(detail).endsWith("changed=bio,icon").doesNotContain("상품권");

        // Emptying the signature hides it under posts.
        assertThat(sendJson("PUT", "/api/admin/members/" + memberId + "/profile", ADMIN, PASSWORD,
                "{\"signature\":\"\",\"removeIcon\":false}").statusCode()).isEqualTo(200);
        assertThat(bios.findById(memberId).orElseThrow().signatureShown()).isFalse();

        // Too long is refused on its field.
        var tooLong = sendJson("PUT", "/api/admin/members/" + memberId + "/profile", ADMIN, PASSWORD,
                "{\"bio\":\"" + "가".repeat(5001) + "\",\"removeIcon\":false}");
        assertThat(tooLong.statusCode()).isEqualTo(400);
    }

    /** Taking icons away removes the present one and says so in the list; unticking lets the member upload again. */
    @Test
    void anAdministratorTakesIconsAwayFromAMemberAndGivesThemBack() throws Exception {
        var created = sendJson("POST", "/api/admin/members", ADMIN, PASSWORD, """
                {"username":"icon-copycat","password":"Spam!pass1","email":"icon-copycat@example.com","nickname":"아이콘흉내"}""");
        long copycat = JsonPath.parse(created.body()).read("$.id", Long.class);
        jdbc.update("UPDATE user_profiles SET icon_file = ? WHERE user_id = ?", "fedcba9876543210fedcba9876543210.png", copycat);
        var path = "/api/admin/members/" + copycat + "/profile";
        assertThat(membersFound()).doesNotContain("아이콘 금지<");

        var banned = sendJson("PUT", path, ADMIN, PASSWORD, "{\"removeIcon\":false,\"iconBanned\":true}");
        assertThat(banned.statusCode()).as(banned.body()).isEqualTo(200);
        assertThat(JsonPath.parse(banned.body()).read("$.iconBanned", Boolean.class)).isTrue();
        assertThat(JsonPath.parse(banned.body()).read("$.iconUrl", String.class)).isNull();
        assertThat(profiles.findIconFile(copycat)).isEmpty();
        assertThat(profileEdits(copycat)).hasSize(1).last().asString().endsWith("changed=icon-banned");
        assertThat(membersFound()).contains("아이콘 금지<");

        // Saved again, or saved without a word about it, nothing changes and nothing is audited.
        sendJson("PUT", path, ADMIN, PASSWORD, "{\"removeIcon\":false,\"iconBanned\":true}");
        sendJson("PUT", path, ADMIN, PASSWORD, "{\"removeIcon\":false}");
        assertThat(profiles.isIconBanned(copycat)).isTrue();
        assertThat(profileEdits(copycat)).hasSize(1);

        assertThat(sendJson("PUT", path, ADMIN, PASSWORD, "{\"removeIcon\":false,\"iconBanned\":false}").statusCode()).isEqualTo(200);
        assertThat(profiles.isIconBanned(copycat)).isFalse();
        assertThat(profileEdits(copycat)).hasSize(2).last().asString().endsWith("changed=icon-allowed");
    }

    private String membersFound() throws Exception {
        return send(request("/admin/members?q=icon-copycat", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body();
    }

    private java.util.List<String> profileEdits(long member) {
        return jdbc.queryForList("SELECT detail FROM admin_audit_logs WHERE action = 'MEMBER_PROFILE_EDIT' AND target_id = ? ORDER BY id",
                String.class, String.valueOf(member));
    }

    @Test
    void theMemberDialogHasTheProfilePart() throws Exception {
        var page = send(request("/admin/members", ADMIN, PASSWORD).setHeader("Accept", "text/html")).body();
        assertThat(page).contains("id=\"info-profile\"", "name=\"bio\"", "name=\"signature\"", "name=\"removeIcon\"", "name=\"iconBanned\"",
                "/admin/members-ui/member-profile");
    }
}
