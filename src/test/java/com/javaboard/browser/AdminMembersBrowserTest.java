package com.javaboard.browser;

import com.javaboard.domain.member.UserGroup;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.repository.member.UserOAuthAccountRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** Members, their groups, levels and points. */
@BrowserTest
class AdminMembersBrowserTest extends AdminBrowserTestSupport {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserOAuthAccountRepository oauthLinks;

    @Autowired
    private com.javaboard.repository.member.UserProfileRepository profiles;

    @Autowired
    private UserGroupRepository groupRepository;

    @Test
    void memberGroupsAreCreatedEditedAndDeletedThroughTheirDialogs() {
        page.navigate("/admin/member-groups");

        page.locator("#open-create").click();
        var create = page.locator("#group-dialog");
        assertThat(create.locator("#group-title")).hasText("신규 그룹 등록");
        assertThat(create.locator("input[name=active]")).isHidden();
        assertThat(create).isVisible();
        // Only the name carries the red *: the description may stay empty, and a code is made when none is typed.
        assertThat(create.locator(".required-mark")).hasCount(1);
        screenshot("admin-group-create");
        create.locator("input[name=code]").fill("x");
        create.locator("input[name=name]").fill("잘못된코드");
        page.locator("#group-submit").click();
        // What the server refused is told at its box, and the dialog stays open.
        assertThat(page.locator(".field-tip")).isVisible();
        assertThat(create.locator("input[name=code]")).hasClass(Pattern.compile("admin-invalid"));

        create.locator("input[name=code]").fill("BROWSER_VIP");
        create.locator("input[name=name]").fill("브라우저VIP");
        page.locator("#group-submit").click();
        expectNotice("회원그룹 '브라우저VIP'을(를) 등록했습니다.");
        var row = groupRow("BROWSER_VIP");
        assertThat(row).containsText("브라우저VIP");

        // ▲ moves the new (last) group one place up; the list comes back in the new order.
        var codes = page.locator(".group-row .group-code");
        int last = codes.count() - 1;
        assertThat(codes.nth(last)).hasText("BROWSER_VIP");
        assertThat(row.locator(".move-item[data-direction=DOWN]")).isDisabled();
        screenshot("admin-group-order-before");
        row.locator(".move-item[data-direction=UP]").click();
        assertThat(codes.nth(last - 1)).hasText("BROWSER_VIP");
        screenshot("admin-group-order-after");

        row.locator(".edit-group").click();
        var edit = page.locator("#group-dialog");
        assertThat(edit.locator("#group-title")).hasText("회원그룹 수정");
        assertThat(edit.locator("input[name=code]")).hasAttribute("readonly", "");
        assertThat(edit.locator("input[name=code]")).hasValue("BROWSER_VIP");
        edit.locator("input[name=name]").fill("브라우저VIP2");
        edit.locator("input[name=active]").uncheck();
        page.locator("#group-submit").click();
        expectNotice("회원그룹 '브라우저VIP2'을(를) 수정했습니다.");
        assertThat(groupRow("BROWSER_VIP")).containsText("꺼짐");

        groupRow("BROWSER_VIP").locator(".delete-group").click();
        assertThat(page.locator("#delete-name")).hasText("브라우저VIP2");
        page.locator("#delete-confirm").click();
        expectNotice("회원그룹 '브라우저VIP2'을(를) 삭제했습니다.");
        assertThat(page.locator("tr.group-row:has(.group-code:text-is('BROWSER_VIP'))")).hasCount(0);
        assertThat(groupCodes()).doesNotContain("BROWSER_VIP");
    }

    @Test
    void unlinkingTheOnlyWayInSaysSoBeforeAndTheVerifiedBoxCountsForANewEmail() {
        var member = members().member("browser-sns-only", null, "네이버만쓰는이");
        oauthLinks.save(new com.javaboard.domain.member.UserOAuthAccount(member, "naver", "browser-sns-only-naver", "sn***@naver.com"));
        page.navigate("/admin/members");
        memberRow("browser-sns-only").locator(".edit-info").click();
        var info = page.locator("#info-dialog");
        var unlink = info.locator(".social-unlink[data-provider=naver]");
        unlink.click();
        assertThat(page.locator("#ask-box-note")).containsText("로그인할 방법이 없어집니다. 비밀번호 찾기도 할 수 없는 회원이라");
        screenshot("admin-member-sns-only");
        page.keyboard().press("Escape");
        assertThat(unlink).isVisible();

        // Twice over: the box stays ticked for the second email too, though the server took the mark away with the first.
        for (var email : java.util.List.of("sns-only-1@example.com", "sns-only-2@example.com")) {
            info.locator("input[name=email]").fill(email);
            info.locator("input[name=emailVerified]").check();
            page.locator("#info-submit").click();
            assertThat(info.locator("[data-unsaved]")).hasText("저장했습니다.");
            assertThat(info.locator("input[name=emailVerified]")).isChecked();
            page.waitForCondition(() -> profiles.findById(member.getId()).orElseThrow().getEmailVerified());
        }

        // A password saved here is another way in: nothing more to say.
        info.locator("input[name=password]").fill(PASSWORD);
        page.locator("#info-submit").click();
        assertThat(info.locator("[data-unsaved]")).hasText("저장했습니다.");
        unlink.click();
        assertThat(page.locator("#ask-box-text")).containsText("네이버 연동을 해제할까요?");
        assertThat(page.locator("#ask-box-note")).hasCount(0);
        agree();
        assertThat(unlink).hasCount(0);
        assertThat(oauthLinks.findByUser_IdAndProvider(member.getId(), "naver")).isEmpty();
    }

    @Test
    void otherScreensOpenInANewTabAndLeaveTheWorkHere() {
        members().member("browser-new-tab", PASSWORD, "새탭으로보는이");
        page.navigate("/admin/members");
        var row = memberRow("browser-new-tab");
        for (var link : java.util.List.of(".member-activity", ".member-points")) {
            var tab = page.waitForPopup(() -> row.locator(link).click());
            tab.waitForLoadState();
            assertThat(tab.url()).containsPattern("/admin/(members/\\d+/activity|points\\?memberId=\\d+)$");
            tab.close();
        }
        row.locator(".edit-info").click();
        var nickname = page.locator("#info-dialog input[name=nickname]");
        nickname.fill("쓰던닉네임");
        var logs = page.waitForPopup(() -> page.locator("#info-sign-ins").click());
        logs.waitForLoadState();
        assertThat(logs.url()).containsPattern("/admin/security-logs\\?member=\\d+$");
        logs.close();
        assertThat(nickname).hasValue("쓰던닉네임");
        page.locator("#info-dialog [data-close]").first().click();
        agree();

        row.locator(".delete-member").click();
        assertThat(page.locator("#delete-again")).containsText("30일 뒤 저절로 완전 삭제됩니다.");
        screenshot("admin-member-delete");
    }

    @Test
    void administratorsGivePointsToOneMemberAndSeeTheHistory() {
        if (userRepository.findByUsername("browser-points").isEmpty()) {
            members().member("browser-points", PASSWORD, "포인트받는이");
        }
        page.navigate("/admin/points");
        page.locator("#open-grant").click();
        var grant = page.locator("#grant-dialog");
        // Enter puts the nickname in and goes on, instead of sending the form with the rest still empty.
        var nickname = grant.locator("input[name=nickname]");
        assertThat(nickname).isFocused();
        nickname.fill("없는회원");
        nickname.press("Enter");
        assertThat(grant.locator(".name-box-status")).hasText("없는회원: 회원을 찾을 수 없습니다.");
        assertThat(nickname).isFocused();
        assertThat(nickname).hasValue("없는회원");
        nickname.fill("포인트받는이");
        nickname.press("Enter");
        assertThat(grant.locator(".name-chip span")).hasText("포인트받는이");
        assertThat(nickname).isHidden();
        assertThat(grant.locator("input[name=side]:checked")).isFocused();
        assertThat(page.locator("#grant-errors")).isHidden();
        screenshot("admin-point-grant-name");
        // × takes the name out again, and "추가" puts one in as Enter does.
        grant.locator("[data-remove]").click();
        assertThat(nickname).isFocused();
        assertThat(nickname).hasValue("");
        assertThat(grant.locator("[data-put]")).isHidden();
        nickname.pressSequentially("포인트받는이");
        screenshot("admin-point-grant-put");
        grant.locator("[data-put]").click();
        assertThat(grant.locator(".name-chip span")).hasText("포인트받는이");
        assertThat(grant.locator("input[name=side]:checked")).isFocused();
        grant.locator("[data-close]").click();
        agree();
        page.locator("#open-grant").click();
        assertThat(grant.locator(".name-chip")).hasCount(0);
        grant.locator("input[name=nickname]").fill("포인트받는이");
        grant.locator("input[name=points]").fill("0");
        grant.locator("input[name=reason]").fill("축하");
        page.locator("#grant-submit").click();
        assertThat(page.locator(".field-tip")).containsText("포인트는 1~1,000,000 사이의 숫자로 적어 주세요.");
        grant.locator("input[name=points]").fill("100");
        assertThat(page.locator("#grant-balance")).containsText("지금 보유 0점 → 저장하면 100점");
        screenshot("admin-point-grant");
        page.locator("#grant-submit").click();
        expectNotice("포인트받는이: 100점을 주었습니다. (보유 100점)");
        page.locator("#point-member").fill("포인트받는이");
        page.locator("form:has(#point-member) button[type=submit]").click();
        assertThat(page.locator("tr.point-row").first()).containsText("축하");
        assertThat(page.locator(".point-balance")).not().hasText("0");

        // From the member list the member is meant by id: the nickname is only a hint, and points go to that member.
        page.navigate("/admin/points?memberId=" + userRepository.findByUsername("browser-points").orElseThrow().getId());
        assertThat(page.locator("#point-member")).hasAttribute("placeholder", "포*****");
        page.locator("#open-grant").click();
        grant.locator("input[name=points]").fill("5");
        grant.locator("input[name=reason]").fill("한 번 더");
        page.locator("#grant-submit").click();
        expectNotice("포*****: 5점을 주었습니다. (보유 105점)");

        // 되돌리기 fills the dialog in with the opposite; taking more than they have is said before it is saved.
        page.locator(".undo-grant").first().click();
        assertThat(grant.locator("input[name=side][value=take]")).isChecked();
        assertThat(grant.locator("input[name=points]")).hasValue("5");
        assertThat(grant.locator("input[name=reason]")).hasValue("잘못 준 포인트 되돌리기");
        assertThat(page.locator("#grant-submit")).hasText("빼기");
        assertThat(page.locator("#grant-balance")).containsText("지금 보유 105점 → 저장하면 100점");
        assertThat(page.locator("#grant-balance [data-short]")).isHidden();
        screenshot("admin-point-undo");
        grant.locator("input[name=points]").fill("200");
        assertThat(page.locator("#grant-balance [data-after]")).hasText("-95점");
        assertThat(page.locator("#grant-balance [data-short]")).isVisible();
        grant.locator("input[name=points]").fill("5");
        page.locator("#grant-submit").click();
        expectNotice("포*****: 5점을 뺐습니다. (보유 100점)");
    }

    @Test
    void aMemberGoesFromSignUpThroughBlockingAndDeletionToPurge() {
        page.navigate("/admin/members");

        page.locator("#open-create").click();
        var create = page.locator("#create-dialog");
        create.locator("input[name=username]").fill("browser-member");
        create.locator("input[name=nickname]").fill("브라우저회원");
        create.locator("input[name=email]").fill("browser-member@example.com");
        create.locator("input[name=password]").fill("password1");
        create.locator("input[name=groupCodes][value=BROWSER_BASE]").check();
        page.locator("#create-submit").click();
        assertThat(page.locator(".field-tip")).isVisible();
        assertThat(page.locator("#create-errors")).isHidden();

        create.locator("input[name=password]").fill(PASSWORD);
        page.locator("#create-submit").click();
        expectNotice("회원 'browser-member'을(를) 등록했습니다.");
        assertThat(memberRow("browser-member").locator(".member-group-badge")).hasText("브라우저기본");

        // "포인트" opens that member's point history (by id; the nickname stays masked).
        screenshot("admin-member-points-link");
        var points = page.waitForPopup(() -> memberRow("browser-member").locator(".member-points").click());
        assertThat(points.locator("#point-member")).hasAttribute("placeholder", "브*****");
        points.close();

        memberRow("browser-member").locator(".edit-groups").click();
        var groups = page.locator("#groups-dialog");
        assertThat(groups.locator("input[name=groupCodes][value=BROWSER_BASE]")).isChecked();
        groups.locator("input[name=groupCodes][value=BROWSER_BASE]").uncheck();
        saveAndClose("#groups-submit", "회원 'br************'의 회원그룹을 변경했습니다.");
        assertThat(memberRow("browser-member").locator(".member-group-badge")).hasCount(0);

        // "개인정보 보기" shows the member whole in their row (audited); the edit dialog reads the details the same way.
        assertThat(memberRow("browser-member").locator(".username")).hasText("br************");
        assertThat(memberRow("browser-member").locator(".joined-time")).hasText("****-**-** **:**");
        memberRow("browser-member").locator(".reveal-info").click();
        assertThat(memberRow("browser-member").locator(".username")).hasText("browser-member");
        assertThat(memberRow("browser-member").locator(".joined-time"))
                .hasText(java.util.regex.Pattern.compile("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}$"));
        assertThat(memberRow("browser-member").locator(".email")).hasText("browser-member@example.com");
        assertThat(memberRow("browser-member").locator(".reveal-info")).hasCount(0);
        screenshot("admin-member-info-shown");
        var naver = new com.javaboard.domain.member.UserOAuthAccount(
                userRepository.findByUsername("browser-member").orElseThrow(), "naver", "browser-member-naver", "br***@naver.com");
        naver.setDisconnectedAt(java.time.Instant.parse("2027-01-01T03:00:00Z"));
        oauthLinks.save(naver);
        memberRow("browser-member").locator(".edit-info").click();
        var info = page.locator("#info-dialog");
        assertThat(info.locator("input[name=nickname]")).hasValue("브라우저회원");
        // The account part: email verified box, SNS links with "해제" (at once) and the sign-in log link.
        assertThat(info.locator("input[name=emailVerified]")).not().isChecked();
        assertThat(info.locator("#info-social-list")).containsText("br***@naver.com");
        assertThat(info.locator(".social-ended")).hasText("2027-01-01 네이버에서 연결 끊음");
        assertThat(info.locator("#info-sign-ins")).hasAttribute("href", java.util.regex.Pattern.compile("/admin/security-logs\\?member=\\d+$"));
        screenshot("admin-member-account");
        info.locator(".social-unlink[data-provider=naver]").click();
        agree();
        assertThat(info.locator(".social-unlink[data-provider=naver]")).hasCount(0);
        info.locator("input[name=emailVerified]").check();
        assertThat(info.locator("input[name=email]")).hasValue("browser-member@example.com");
        info.locator("input[name=email]").fill("bad");
        page.locator("#info-submit").click();
        assertThat(page.locator(".field-tip")).isVisible();
        assertThat(page.locator("#info-errors")).isHidden();
        info.locator("input[name=nickname]").fill("브라우저회원3");
        info.locator("input[name=email]").fill("browser-member2@example.com");
        assertThat(info.locator("select[name=level]")).hasValue("2");
        info.locator("select[name=level]").selectOption("3");
        page.locator("#info-submit").click();
        assertThat(info.locator("[data-unsaved]")).hasText("저장했습니다.");
        // The dialog is still there, to change what was just saved.
        info.locator("input[name=nickname]").fill("브라우저회원2");
        info.locator("select[name=level]").selectOption("4");
        saveAndClose("#info-submit", "회원 'browser-member'의 정보를 수정했습니다.");
        assertThat(memberRow("browser-member").locator(".nickname")).hasText("브******");
        assertThat(memberRow("browser-member").locator(".member-level")).hasAttribute("data-level", "4");

        // One who never had an email is saved without it; the verified box comes with an email.
        members().member("browser-no-email", PASSWORD, "이메일없는회원");
        page.reload();
        memberRow("browser-no-email").locator(".edit-info").click();
        var mark = info.locator(".opt-row:has(input[name=email]) .required-mark");
        assertThat(info).isVisible(); // Before it opens its box is empty and the mark out of sight too.
        assertThat(info.locator("input[name=email]")).hasValue("");
        assertThat(mark).isHidden();
        assertThat(info.locator("#info-email-verified")).isHidden();
        info.locator("input[name=email]").fill("a");
        assertThat(info.locator("#info-email-verified")).isVisible();
        info.locator("input[name=email]").fill("");
        screenshot("admin-member-no-email");
        info.locator("input[name=nickname]").fill("이메일없는회원2");
        saveAndClose("#info-submit", "회원 'browser-no-email'의 정보를 수정했습니다.");
        memberRow("browser-member").locator(".edit-info").click();
        assertThat(mark).isVisible();
        info.locator("[data-close]").first().click();

        // The level filter keeps only the members at that level; the bulk tool moves them back.
        page.locator("#member-filter select[name=level]").selectOption("4");
        page.waitForURL("**/admin/members?*level=4*");
        assertThat(memberRow("browser-member")).hasCount(1);
        page.locator("#open-bulk-level").click();
        var bulk = page.locator("#bulk-level-dialog");
        assertThat(bulk.locator("select[name=from]")).hasValue("");
        assertThat(bulk.locator("select[name=to]")).hasValue("");
        page.locator("#bulk-level-submit").click();
        assertThat(page.locator(".field-tip")).hasText("레벨을 고르세요.");
        screenshot("admin-bulk-level-empty");
        bulk.locator("select[name=from]").selectOption("4");
        bulk.locator("select[name=to]").selectOption("2");
        screenshot("admin-member-level-bulk");
        page.locator("#bulk-level-submit").click();
        agree();
        expectNotice("회원 1명의 레벨을 2(으)로 바꿨습니다.");
        page.navigate("/admin/members");

        // A mistake is taken back from the same dialog, then made right.
        page.locator("#open-bulk-level").click();
        assertThat(bulk).containsText("레벨 4 이상 → 2, 회원 1명");
        screenshot("admin-bulk-level-latest");
        page.locator("#level-undo-open").click();
        assertThat(page.locator("#level-undo-dialog")).containsText("레벨 2로 바뀐 회원 1명을 원래 레벨로 되돌립니다.");
        screenshot("admin-bulk-level-undo");
        page.locator("#level-undo-confirm").click();
        expectNotice("레벨 변경을 되돌렸습니다.");
        assertThat(memberRow("browser-member").locator(".member-level")).hasAttribute("data-level", "4");
        page.locator("#open-bulk-level").click();
        assertThat(page.locator("#level-undo-open")).hasCount(0);
        bulk.locator("select[name=from]").selectOption("4");
        bulk.locator("select[name=to]").selectOption("2");
        page.locator("#bulk-level-submit").click();
        agree();
        expectNotice("회원 1명의 레벨을 2(으)로 바꿨습니다.");
        page.navigate("/admin/members");

        // Blocking asks for a reason and for how long, with nothing chosen beforehand.
        memberRow("browser-member").locator(".toggle-status").click();
        var block = page.locator("#block-dialog");
        // Whom it is about, as the list shows them: masked, and whole once "개인정보 보기" was pressed.
        assertThat(block.locator("#block-who")).containsText("br************ · br****@example.com");
        assertThat(block.locator("#block-who")).containsText("레벨 2 · 가입 ****-**-**");
        block.locator("[data-close]").click();
        memberRow("browser-member").locator(".reveal-info").click();
        assertThat(memberRow("browser-member").locator(".username")).hasText("browser-member");
        memberRow("browser-member").locator(".toggle-status").click();
        assertThat(block.locator("#block-who")).containsText("브라우저회원2 회원 번호 ");
        assertThat(block.locator("#block-who")).containsText("browser-member · browser-member2@example.com");
        assertThat(block.locator("input[name=period]:checked")).hasCount(0);
        page.locator("#block-submit").click();
        assertThat(page.locator(".field-tip")).containsText("차단하는 이유를 입력하세요.");
        block.locator("input[name=reason]").fill("광고 글 반복");
        page.locator("#block-submit").click();
        assertThat(page.locator(".field-tip")).containsText("차단 기간을 고르세요.");
        block.locator("input[name=period][value=none]").check();
        assertThat(page.locator("#block-ends")).hasText("차단을 풀 때까지 계속됩니다.");
        block.locator("input[name=period][value=day]").check();
        assertThat(block.locator("input[name=expiresOn]")).isVisible();
        assertThat(page.locator("#block-ends")).isHidden();
        block.locator("input[name=period][value='7']").check();
        assertThat(block.locator("input[name=expiresOn]")).isHidden();
        assertThat(page.locator("#block-ends")).containsText("일이 끝나면 저절로 풀립니다.");
        screenshot("admin-member-block");
        page.locator("#block-submit").click();
        expectNotice("회원 'br************'을(를) 차단했습니다.");
        assertThat(memberRow("browser-member").locator(".member-status-badge")).hasText("차단");
        assertThat(memberRow("browser-member").locator(".blocked-until")).containsText("까지");
        assertThat(memberRow("browser-member").locator(".block-reason")).hasText("이유: 광고 글 반복");
        screenshot("admin-member-blocked");

        memberRow("browser-member").locator(".delete-member").click();
        page.locator("#delete-confirm").click();
        expectNotice("회원 'br************'을(를) 삭제했습니다. 탈퇴 회원 메뉴에서 확인할 수 있습니다.");
        assertThat(memberRow("browser-member")).hasCount(0);

        page.navigate("/admin/withdrawn-members");
        memberRow("browser-member").locator(".restore-member").click();
        assertThat(page.locator("#restore-username")).hasText("br************");
        page.locator("#restore-confirm").click();
        expectNotice("탈퇴 회원 'br************'을(를) 복구했습니다. 회원 관리에서 볼 수 있습니다.");
        assertThat(memberRow("browser-member")).hasCount(0);
        page.navigate("/admin/members");
        memberRow("browser-member").locator(".delete-member").click();
        page.locator("#delete-confirm").click();
        expectNotice("회원 'br************'을(를) 삭제했습니다. 탈퇴 회원 메뉴에서 확인할 수 있습니다.");

        // A purge needs the member's whole username, which the server compares: the list and the dialog show it masked.
        page.navigate("/admin/withdrawn-members");
        var row = memberRow("browser-member");
        row.locator(".purge-member").click();
        assertThat(page.locator("#purge-username")).hasText("br************");
        assertThat(page.locator("#purge-confirm")).isDisabled();
        page.locator("#purge-typed").fill("br************");
        page.locator("#purge-confirm").click();
        assertThat(page.locator(".field-tip")).containsText("이 회원의 아이디가 아닙니다.");
        page.locator("#purge-typed").fill("browser-member");
        screenshot("admin-withdrawn-purge");
        page.locator("#purge-confirm").click();
        expectNotice("탈퇴 회원 'br************'을(를) 완전 삭제했습니다.");
        assertThat(userRepository.findByUsername("browser-member")).isEmpty();
    }

    @Test
    void memberLevelsAreRenamedAndTheHighestLevelChanges() {
        page.navigate("/admin/member-levels");
        assertThat(page.locator("tr.level-row")).hasCount(10);
        page.locator("tr.level-row[data-level='3'] .edit-level").click();
        var dialog = page.locator("#level-dialog");
        assertThat(dialog.locator("input[name=name]")).hasValue("레벨 3");
        dialog.locator("input[name=name]").fill("새싹");
        screenshot("admin-member-level-edit");
        page.locator("#level-submit").click();
        expectNotice("레벨 3 '새싹'을(를) 저장했습니다.");
        assertThat(page.locator("tr.level-row[data-level='3'] .level-name")).hasText("새싹");

        page.locator("#highest-level").fill("12");
        page.locator("#highest-submit").click();
        expectNotice("최고 레벨을 12(으)로 저장했습니다.");
        assertThat(page.locator("tr.level-row")).hasCount(12);
        page.locator("#highest-level").fill("10");
        page.locator("#highest-submit").click();
        expectNotice("최고 레벨을 10(으)로 저장했습니다.");

        // Lowering asks where the members and settings of the levels that go away move to.
        long member = members().member("browser-level", PASSWORD, "레벨회원").getId();
        jdbcTemplate.update("UPDATE users SET member_level = 9 WHERE id = ?", member);
        siteSettings().set("block.min_level", "10");
        page.locator("#highest-level").fill("8");
        page.locator("#highest-submit").click();
        var lower = page.locator("#lower-dialog");
        assertThat(lower).containsText("없어지는 레벨: 9~10");
        assertThat(lower.locator("select[name='member:9']")).hasValue("8");
        lower.locator("select[name='member:9']").selectOption("7");
        screenshot("admin-member-levels-lower");
        page.locator("#lower-submit").click();
        expectNotice("최고 레벨을 8(으)로 저장했습니다.");
        assertThat(page.locator("tr.level-row[data-level='7'] .level-members")).hasText("1");
        screenshot("admin-member-levels-latest");
        page.locator("#level-undo-open").click();
        var undo = page.locator("#level-undo-dialog");
        assertThat(undo).containsText("최고 레벨을 8에서 10으로 되돌리고");
        assertThat(undo).containsText("회원 1명의 원래 레벨");
        screenshot("admin-member-levels-undo");
        page.locator("#level-undo-confirm").click();
        expectNotice("레벨 변경을 되돌렸습니다.");
        assertThat(page.locator("tr.level-row")).hasCount(10);
        assertThat(page.locator("tr.level-row[data-level='9'] .level-members")).hasText("1");
        page.locator("tr.level-row[data-level='3'] .edit-level").click();
        dialog.locator("input[name=name]").fill("레벨 3");
        page.locator("#level-submit").click();
        expectNotice("레벨 3 '레벨 3'을(를) 저장했습니다.");
        // Other classes share this database and count the members of level 9.
        jdbcTemplate.update("UPDATE users SET member_level = 2 WHERE id = ?", member);
        siteSettings().set("block.min_level", "2");
    }

    private java.util.stream.Stream<String> groupCodes() {
        return groupRepository.findAllByOrderBySortOrderAscIdAsc().stream().map(UserGroup::getCode);
    }

    private Locator groupRow(String code) {
        return page.locator("tr.group-row:has(.group-code:text-is('" + code + "'))");
    }

    /** The member's row, by id: the lists show usernames masked. */
    private Locator memberRow(String username) {
        return page.locator("tr.member-row[data-id='" + userRepository.findByUsername(username).orElseThrow().getId() + "']");
    }
}
