package com.javaboard.controller.banner;

import com.javaboard.domain.banner.BannerSpot;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.banner.BannerCounter;
import com.javaboard.support.WebIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Accounts and helpers for the banner tests. Banners show on every site page of the shared Spring context (an AdSense
 * banner even changes their Content-Security-Policy), so each test removes the banners it made.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class BannerTestSupport extends WebIntegrationTest {

    protected static final String PASSWORD = "Banner!pass1";
    protected static final String GROUPS = "/api/admin/banner-groups";
    protected static final String BANNERS = "/api/admin/banners";
    /** The smallest valid PNG start: the signature, then anything. */
    protected static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R'};

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected AdminUserRepository adminUserRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected BannerCounter counter;

    /** The administrator with every menu, created once per class. */
    protected abstract String admin();

    @BeforeAll
    void seedAdmin() {
        var user = userRepository.save(new User(admin(), passwordEncoder.encode(PASSWORD)));
        grantAllAdminMenus(adminUserRepository.save(new AdminUser(user, AdminRole.ADMIN)));
    }

    @AfterEach
    void removeBanners() {
        counter.flush();
        jdbcTemplate.update("DELETE FROM banner_daily_stats");
        jdbcTemplate.update("DELETE FROM deleted_banners");
        jdbcTemplate.update("DELETE FROM banner_group_banners");
        jdbcTemplate.update("DELETE FROM banners");
        jdbcTemplate.update("DELETE FROM banner_group_slots");
        jdbcTemplate.update("DELETE FROM banner_groups");
    }

    protected HttpResponse<String> call(String method, String path, String body) throws Exception {
        return sendJson(method, path, admin(), PASSWORD, body);
    }

    /** A group in {@code slots} (names, with commas between several). */
    protected long createGroup(String code, String slots) throws Exception {
        var response = call("POST", GROUPS, """
                {"code":"%s","name":"그룹 %s","slots":["%s"],"active":true}""".formatted(code, code, slots.replace(",", "\",\"")));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }

    /** Puts the group where another one is, as could be before a place was one group's alone; its banners are to be made after. */
    protected void putWithAnother(long group, String place) {
        for (var spot : BannerSpot.each(List.of(BannerSpot.valueOf(place)))) {
            jdbcTemplate.update("INSERT INTO banner_group_slots (banner_group_id, slot, screen) VALUES (?, ?, ?)",
                    group, spot.slot().name(), spot.screen().name());
        }
    }

    /** Uploads a file as the admin dialog does; returns the answer. */
    protected HttpResponse<String> upload(String filename, byte[] content) throws Exception {
        return uploadFile(BANNERS + "/images", admin(), PASSWORD, filename, "image/png", content);
    }

    /** Uploads a PNG that does not tell its size and returns the stored name. */
    protected String uploadPng() throws Exception {
        return uploadPng(PNG);
    }

    /** Uploads a PNG and returns the stored name. */
    protected String uploadPng(byte[] content) throws Exception {
        var response = upload("banner.png", content);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.imageFile", String.class);
    }

    protected static String imageBanner(long groupId, String name, String imageFile, String link, String extra) {
        return """
                {"groupIds":[%d],"name":"%s","type":"IMAGE","imageFile":"%s","imageAlt":"%s 안내",
                 "linkUrl":%s,"openInNewWindow":true,"sortOrder":0,"active":true%s}"""
                .formatted(groupId, name, imageFile, name, link == null ? "null" : "\"" + link + "\"", extra);
    }

    protected static String adSenseBanner(long groupId, String name) {
        return """
                {"groupIds":[%d],"name":"%s","type":"ADSENSE","adsenseClient":"ca-pub-1234567890123456",
                 "adsenseSlot":"9876543210","sortOrder":0,"active":true}""".formatted(groupId, name);
    }

    protected long createBanner(String body) throws Exception {
        var response = call("POST", BANNERS, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JsonPath.parse(response.body()).read("$.id", Long.class);
    }
}
