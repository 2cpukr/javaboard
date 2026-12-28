package com.javaboard.controller.minigame.vote;

import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.minigame.vote.DailyVoteMemberCleaner;
import com.javaboard.support.TextOrder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The daily vote's photos (who puts them up and takes them down, what they pay, when their files go) and changing a
 * candidate before anyone has recommended it. Usernames start with "votep-".
 */
class DailyVotePhotoTest extends DailyVoteWebTest {

    @Autowired
    private AttachmentStore store;

    @Autowired
    private DailyVoteMemberCleaner cleaner;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeAll
    void seed() {
        members(Map.of("votep-author", "사진올린이", "votep-one", "사진하나", "votep-two", "사진둘", "votep-three", "사진셋"));
        open();
    }

    private String sendWithPhoto(HttpClient client, String path, Map<String, ?> values, int width) throws Exception {
        var answer = submitMultipart(client, PAGE, path, values, List.of(new Part("files", "a.png", "image/png", png(width, 600))));
        return answer.statusCode() == 302 ? page(client, location(answer)) : answer.body();
    }

    private String addWithPhoto(String member, String a, String b) throws Exception {
        return sendWithPhoto(member(member), PAGE + "/candidates", Map.of("choiceA", a, "choiceB", b), 900);
    }

    private long photoOf(long candidate) {
        return number("SELECT id FROM daily_vote_photos WHERE candidate_id = ?", candidate);
    }

    private long photos() {
        return number("SELECT count(*) FROM daily_vote_photos");
    }

    private String storedName() {
        return jdbcTemplate.queryForObject("SELECT stored_name FROM daily_vote_photos", String.class);
    }

    private int status(String path) throws Exception {
        return get(browser(), path).statusCode();
    }

    private HttpClient admin() throws Exception {
        makeAdmin();
        var admin = browser();
        login(admin, "vote-admin", PASSWORD);
        return admin;
    }

    /** Hangs the candidate as the vote of now, recommended by these members. */
    private void hang(long candidate, String... members) throws Exception {
        for (var member : members) {
            recommend(member, candidate, true);
        }
        jdbcTemplate.update("DELETE FROM daily_votes");
        picker.nightly();
    }

    @Test
    void aCandidatesPhotoIsSeenByAllAndGoesWithItsFile() throws Exception {
        assertThat(addWithPhoto("votep-author", "공랭", "수랭")).contains("후보를 올렸습니다.", "alt=\"공랭 vs 수랭 사진\"");
        long photo = photoOf(candidate("공랭"));
        assertThat(page(browser(), PAGE)).contains(PAGE + "/photos/" + photo + "?size=small").doesNotContain("사진 내리기", "사진 넣기");
        assertThat(status(PAGE + "/photos/" + photo)).isEqualTo(200);
        assertThat(status(PAGE + "/photos/" + photo + "?size=small")).isEqualTo(200);
        var file = storedName();
        assertThat(store.find(file)).isPresent();

        send(member("votep-author"), PAGE + "/candidates/" + candidate("공랭") + "/delete", Map.of());
        assertThat(photos()).isZero();
        assertThat(store.find(file)).isEmpty();
        assertThat(status(PAGE + "/photos/" + photo)).isEqualTo(404);
    }

    @Test
    void whatIsNoPictureIsRefusedAndNothingIsPutUp() throws Exception {
        var answer = submitMultipart(member("votep-author"), PAGE, PAGE + "/candidates", Map.of("choiceA", "공랭", "choiceB", "수랭"),
                List.of(new Part("files", "a.png", "image/png", "<svg onload=alert(1)>".getBytes())));
        assertThat(answer.body()).contains("이미지 파일(PNG, JPEG, GIF, WebP)만", "value=\"공랭\"");
        assertThat(number("SELECT count(*) FROM daily_vote_candidates")).isZero();
        assertThat(photos()).isZero();
    }

    @Test
    void theMembersOwnPhotoPaysMoreUntilAnAdministratorTakesItDown() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        long id = candidate("공랭");
        hang(id, "votep-one", "votep-two", "votep-three");
        assertThat(points("votep-author")).isEqualTo(150);
        var admin = admin();
        assertThat(page(admin, PAGE)).satisfies(TextOrder.inOrder("사진만 내릴까요? 사진으로 받은 포인트는 회수됩니다.", "id=\"vote-photo\"", "alt=\"공랭 vs 수랭 사진\""));

        long photo = photoOf(id);
        assertThat(send(admin, PAGE + "/photos/" + photo + "/remove", Map.of())).contains("사진을 내렸습니다.", ">공랭<")
                .doesNotContain("alt=\"공랭 vs 수랭 사진\"");
        assertThat(lastAudit("DAILY_VOTE_ADMIN_PHOTO_REMOVE")).containsEntry("target_id", String.valueOf(photo));
        assertThat(points("votep-author")).isEqualTo(100);

        assertThat(sendWithPhoto(admin, PAGE + "/photos", Map.of("vote", number("SELECT max(id) FROM daily_votes")), 900))
                .contains("사진을 넣었습니다.", "alt=\"공랭 vs 수랭 사진\"", "data-confirm=\"사진만 내릴까요?\"");
        assertThat(points("votep-author")).as("not theirs").isEqualTo(100);
        assertThat(sendWithPhoto(admin, PAGE + "/photos", Map.of("candidate", id), 900)).contains("사진이 이미 있습니다.");

        send(admin, PAGE + "/candidates/" + id + "/report", Map.of());
        assertThat(points("votep-author")).as("the whole vote taken down").isZero();
        assertThat(photos()).isZero();
    }

    @Test
    void takenDownWithItsVoteTheMembersPhotoPaysNothing() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        hang(candidate("공랭"), "votep-one", "votep-two", "votep-three");
        send(admin(), PAGE + "/candidates/" + candidate("공랭") + "/report", Map.of());
        assertThat(points("votep-author")).isZero();
        assertThat(photos()).isZero();
    }

    @Test
    void anAdministratorsPhotoPaysAsWordsAloneAndOnlyTheyChangePhotos() throws Exception {
        add(member("votep-author"), "공랭", "수랭");
        long id = candidate("공랭");
        assertThat(submitMultipart(member("votep-one"), PAGE, PAGE + "/photos", Map.of("candidate", id),
                List.of(new Part("files", "a.png", "image/png", png(900, 600)))).statusCode()).isEqualTo(403);
        assertThat(sendWithPhoto(admin(), PAGE + "/photos", Map.of("candidate", id), 900)).contains("사진을 넣었습니다.");
        assertThat(submitForm(member("votep-author"), PAGE, PAGE + "/photos/" + photoOf(id) + "/remove", Map.of()).statusCode()).isEqualTo(403);
        assertThat(photos()).isEqualTo(1);
        hang(id, "votep-one", "votep-two", "votep-three");
        assertThat(points("votep-author")).isEqualTo(100);
    }

    @Test
    void aQuestionOfTheStockHasItsPhotoWhileItHangs() throws Exception {
        page(browser(), PAGE);
        var admin = admin();
        assertThat(sendWithPhoto(admin, PAGE + "/photos", Map.of("vote", number("SELECT max(id) FROM daily_votes")), 900)).contains("사진을 넣었습니다.");
        var file = storedName();
        picker.nightly();
        assertThat(page(browser(), PAGE)).contains("class=\"vote-photo ");
        jdbcTemplate.update("UPDATE daily_votes SET vote_date = ?", java.sql.Date.valueOf(today().minusDays(7)));
        picker.nightly();
        assertThat(photos()).isZero();
        assertThat(store.find(file)).isEmpty();
    }

    @Test
    void theirPhotoGoesWithAPurgedMember() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        var file = storedName();
        transactions.executeWithoutResult(status -> cleaner.clean(id("votep-author")));
        assertThat(photos()).isZero();
        assertThat(store.find(file)).isEmpty();
    }

    @Test
    void itsMemberChangesACandidateUntilSomebodyRecommendsIt() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        add(member("votep-two"), "산", "바다");
        long id = candidate("공랭");
        var edit = PAGE + "/candidates/" + id + "/edit";
        var author = member("votep-author");
        assertThat(page(author, PAGE)).contains(edit);
        assertThat(page(member("votep-one"), PAGE)).doesNotContain("/edit\"");
        assertThat(page(author, edit)).contains("내 후보 수정", "value=\"공랭\"", ">저장</button>", "data-kept=");
        assertThat(send(member("votep-one"), edit, Map.of("choiceA", "해킹", "choiceB", "수랭"))).contains("이미 걸렸거나 없어진 후보");

        assertThat(send(author, edit, Map.of("choiceA", "바다", "choiceB", "산"))).contains("같은 후보가 이미 있습니다.");
        assertThat(send(author, edit, Map.of("choiceA", "spam.com", "choiceB", "산"))).contains("링크는 넣을 수 없습니다.");
        long first = photoOf(id);
        assertThat(send(author, edit, Map.of("choiceA", "공랭", "choiceB", "일체형 수랭"))).contains("후보를 고쳤습니다.", "공랭 vs 일체형 수랭");
        assertThat(photoOf(id)).as("the photo stays").isEqualTo(first);
        var file = storedName();
        sendWithPhoto(author, edit, Map.of("choiceA", "공랭", "choiceB", "수랭"), 800);
        assertThat(photoOf(id)).isNotEqualTo(first);
        assertThat(store.find(file)).isEmpty();
        send(author, edit, Map.of("choiceA", "공랭", "choiceB", "수랭", "photoGone", "true"));
        assertThat(photos()).isZero();

        var one = member("votep-one");
        assertThat(send(one, PAGE + "/candidates/" + id + "/recommend", Map.of("on", true, "seen", 0))).contains("그사이 내용이 바뀌었습니다.");
        assertThat(number("SELECT recommends FROM daily_vote_candidates WHERE id = ?", id)).isZero();
        send(one, PAGE + "/candidates/" + id + "/recommend", Map.of("on", true, "seen", 3));
        assertThat(page(author, PAGE)).doesNotContain(edit);
        assertThat(send(author, edit, Map.of("choiceA", "다른", "choiceB", "말"))).contains("고칠 수 없습니다.");
        assertThat(candidate("공랭")).isEqualTo(id);
    }

    @Test
    void aReportedCandidateIsNotChanged() throws Exception {
        add(member("votep-author"), "공랭", "수랭");
        long id = candidate("공랭");
        give("votep-one", 100);
        report("votep-one", id);
        assertThat(send(member("votep-author"), PAGE + "/candidates/" + id + "/edit", Map.of("choiceA", "다른", "choiceB", "말")))
                .contains("확인 중인 후보는 고칠 수 없습니다.").doesNotContain("신고받");
        assertThat(candidate("공랭")).isEqualTo(id);
    }

    /** The candidate itself stays as taken down for a week, not its photo. */
    @Test
    void aReportedCandidateItsMemberDeletesLosesItsPhotoAtOnce() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        long id = candidate("공랭");
        long photo = photoOf(id);
        var file = storedName();
        give("votep-one", 100);
        report("votep-one", id);
        assertThat(send(member("votep-author"), PAGE + "/candidates/" + id + "/delete", Map.of())).contains("후보를 지웠습니다.");
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE id = ?", id)).isEqualTo(1);
        assertThat(photos()).isZero();
        assertThat(store.find(file)).isEmpty();
        assertThat(status(PAGE + "/photos/" + photo)).isEqualTo(404);
    }
}
