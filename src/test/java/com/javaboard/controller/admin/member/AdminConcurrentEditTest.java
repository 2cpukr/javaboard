package com.javaboard.controller.admin.member;

import com.javaboard.domain.member.MemberBio;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.MemberBioRepository;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.member.MemberEditMerge;
import com.javaboard.support.SqlLog;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two administrators editing one member at once: a save writes only the columns it changed, and the edit dialogs
 * keep what the other administrator changed meanwhile ({@link MemberEditMerge}).
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog")
class AdminConcurrentEditTest extends WebIntegrationTest {

    private static final String ADMIN = "concurrent-edit-admin";
    private static final String PASSWORD = "C0ncurrent!pass";
    private static final String API = "/api/admin/members/";

    @Autowired private UserRepository users;
    @Autowired private AdminUserRepository admins;
    @Autowired private UserProfileRepository profiles;
    @Autowired private MemberBioRepository bios;
    @Autowired private UserGroupRepository groups;
    @Autowired private UserGroupMemberRepository memberships;
    @Autowired private PasswordEncoder encoder;

    @BeforeAll
    void seed() {
        grantAllAdminMenus(admins.save(new AdminUser(users.save(new User(ADMIN, encoder.encode(PASSWORD))), AdminRole.ADMIN)));
        groups.save(new UserGroup("CE_ONE", "동시1", null));
        groups.save(new UserGroup("CE_TWO", "동시2", null));
        groups.save(new UserGroup("CE_THREE", "동시3", null));
    }

    @Test
    void savingAnotherColumnNeverWritesBackPointsOrUnreadCounts() throws Exception {
        Long id = member("ce-columns");
        var statements = SqlLog.during(() -> assertThat(sendJson("PATCH", API + id + "/status", ADMIN, PASSWORD,
                "{\"status\":\"BLOCKED\",\"reason\":\"광고\",\"noEnd\":true}").statusCode()).isEqualTo(200));
        var update = statements.stream().map(sql -> sql.toLowerCase(Locale.ROOT))
                .filter(sql -> sql.startsWith("update users ")).toList();
        assertThat(update).hasSize(1);
        assertThat(update.getFirst()).contains("status").doesNotContain("points", "unread_notifications",
                "unread_messages", "password_hash", "member_level");
    }

    @Test
    void twoInfoDialogsKeepEachOthersFieldsAndRefuseTheSameField() throws Exception {
        Long id = member("ce-info");
        // Both dialogs opened with nickname "ce-info-nick" and email "ce-info@example.com".
        assertThat(info(id, "{\"nickname\":\"첫닉네임\",\"email\":\"ce-info@example.com\","
                + "\"nicknameBefore\":\"ce-info-nick\",\"emailBefore\":\"ce-info@example.com\"}").statusCode()).isEqualTo(200);
        // The second dialog changes only the email: the first administrator's nickname stays.
        assertThat(info(id, "{\"nickname\":\"ce-info-nick\",\"email\":\"second@example.com\","
                + "\"nicknameBefore\":\"ce-info-nick\",\"emailBefore\":\"CE-INFO@example.com\"}").statusCode()).isEqualTo(200);
        var profile = profiles.findById(id).orElseThrow();
        assertThat(profile.getNickname()).isEqualTo("첫닉네임");
        assertThat(profile.getEmail()).isEqualTo("second@example.com");

        // Changing the nickname the other administrator already changed is refused, and nothing is saved.
        var clash = info(id, "{\"nickname\":\"둘째닉네임\",\"email\":\"third@example.com\","
                + "\"nicknameBefore\":\"ce-info-nick\",\"emailBefore\":\"second@example.com\"}");
        assertThat(clash.statusCode()).isEqualTo(409);
        assertThat(JsonPath.parse(clash.body()).read("$.detail", String.class)).isEqualTo(MemberEditMerge.CONFLICT);
        assertThat(profiles.findById(id).orElseThrow().getEmail()).isEqualTo("second@example.com");

        // Without the opening values the request saves what it sends, as before.
        assertThat(info(id, "{\"nickname\":\"그대로\",\"email\":\"second@example.com\"}").statusCode()).isEqualTo(200);
        assertThat(profiles.findById(id).orElseThrow().getNickname()).isEqualTo("그대로");
    }

    @Test
    void twoGroupDialogsKeepBothAdministratorsChanges() throws Exception {
        Long id = member("ce-groups");
        assertThat(groups(id, "{\"groupCodes\":[\"CE_ONE\"],\"groupCodesBefore\":[]}").statusCode()).isEqualTo(200);
        // The second dialog, opened before, adds another group: the first one stays.
        assertThat(groups(id, "{\"groupCodes\":[\"CE_TWO\"],\"groupCodesBefore\":[]}").statusCode()).isEqualTo(200);
        assertThat(codes(id)).containsExactlyInAnyOrder("CE_ONE", "CE_TWO");
        // Removing in a stale dialog removes only that group.
        assertThat(groups(id, "{\"groupCodes\":[\"CE_THREE\"],\"groupCodesBefore\":[\"CE_ONE\"]}").statusCode()).isEqualTo(200);
        assertThat(codes(id)).containsExactlyInAnyOrder("CE_TWO", "CE_THREE");
    }

    @Test
    void twoProfileDialogsRefuseChangingTheSameText() throws Exception {
        Long id = member("ce-profile");
        var bio = new MemberBio(id);
        bio.change("처음 소개", null, true);
        bio.changeSignature("처음 서명");
        bios.save(bio);

        assertThat(profile(id, "{\"bio\":\"첫 관리자 소개\",\"removeIcon\":false,"
                + "\"bioBefore\":\"처음 소개\",\"signatureBefore\":\"처음 서명\"}").statusCode()).isEqualTo(200);
        assertThat(profile(id, "{\"signature\":\"둘째 서명\",\"removeIcon\":false,"
                + "\"bioBefore\":\"처음 소개\",\"signatureBefore\":\"처음 서명\"}").statusCode()).isEqualTo(200);
        var saved = bios.findById(id).orElseThrow();
        assertThat(saved.getContent()).isEqualTo("첫 관리자 소개");
        assertThat(saved.getSignature()).isEqualTo("둘째 서명");

        assertThat(profile(id, "{\"bio\":\"둘째 소개\",\"removeIcon\":false,"
                + "\"bioBefore\":\"처음 소개\",\"signatureBefore\":\"둘째 서명\"}").statusCode()).isEqualTo(409);
        assertThat(bios.findById(id).orElseThrow().getContent()).isEqualTo("첫 관리자 소개");
    }

    private Long member(String username) throws Exception {
        var created = sendJson("POST", "/api/admin/members", ADMIN, PASSWORD, """
                {"username":"%s","password":"S3cure!pass","email":"%s@example.com","nickname":"%s-nick"}""".formatted(username, username, username));
        assertThat(created.statusCode()).isEqualTo(201);
        return JsonPath.parse(created.body()).read("$.id", Long.class);
    }

    private java.net.http.HttpResponse<String> info(Long id, String body) throws Exception {
        return sendJson("PUT", API + id, ADMIN, PASSWORD, body);
    }

    private java.net.http.HttpResponse<String> groups(Long id, String body) throws Exception {
        return sendJson("PATCH", API + id + "/groups", ADMIN, PASSWORD, body);
    }

    private java.net.http.HttpResponse<String> profile(Long id, String body) throws Exception {
        return sendJson("PUT", API + id + "/profile", ADMIN, PASSWORD, body);
    }

    private List<String> codes(Long id) {
        return memberships.findAllByUser_IdInOrderByGroup_IdAsc(List.of(id)).stream()
                .map(membership -> membership.getGroup().getCode()).toList();
    }
}
