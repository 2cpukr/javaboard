package com.javaboard.controller.minigame.vote;

import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.minigame.vote.DailyVoteMemberCleaner;
import com.javaboard.support.TextOrder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The daily vote's photos (who puts them up and takes them down, what they pay, when their files go) and changing a
 * candidate before anyone has recommended it. Usernames start with "votep-".
 */
class DailyVotePhotoTest extends DailyVoteWebTest {

    private static final String PHOTOS = PAGE + "/photos";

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

    /** {@code boxes}: the form's, each with a photo. */
    private String sendWithPhoto(HttpClient client, String path, Map<String, ?> values, int width, String... boxes) throws Exception {
        var parts = new ArrayList<Part>();
        for (var box : boxes) {
            parts.add(new Part(box, "a.png", "image/png", png(width, 600)));
        }
        var answer = submitMultipart(client, PAGE, path, values, parts);
        return answer.statusCode() == 302 ? page(client, location(answer)) : answer.body();
    }

    /** The administrator's form for photos sent; {@code boxes}: those with a new one. */
    private String change(Map<String, ?> values, String... boxes) throws Exception {
        return sendWithPhoto(admin(), PHOTOS, values, 900, boxes);
    }

    private static String photosOf(long candidate) {
        return PAGE + "/candidates/" + candidate + "/photos";
    }

    private long vote() {
        return number("SELECT max(id) FROM daily_votes");
    }

    private String addWithPhoto(String member, String a, String b) throws Exception {
        return sendWithPhoto(member(member), PAGE + "/candidates", Map.of("choiceA", a, "choiceB", b), 900, "filesA");
    }

    private long photoOf(long candidate) {
        return number("SELECT id FROM daily_vote_photos WHERE candidate_id = ?", candidate);
    }

    private long photoOf(long candidate, String side) {
        return number("SELECT id FROM daily_vote_photos WHERE candidate_id = ? AND side = ?", candidate, side);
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
        assertThat(addWithPhoto("votep-author", "공랭", "수랭")).contains("vs를 올렸습니다.", "alt=\"공랭 사진\"");
        long photo = photoOf(candidate("공랭"));
        assertThat(page(browser(), PAGE)).contains(PAGE + "/photos/" + photo + "?size=small").doesNotContain("사진 넣기", ">수정</a>");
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
                List.of(new Part("filesB", "a.png", "image/png", "<svg onload=alert(1)>".getBytes())));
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
        assertThat(page(admin, PAGE)).contains(PAGE + "/" + vote() + "/photos?page=1\"").doesNotContain("id=\"vote-change\"");
        long photo = photoOf(id);
        assertThat(page(admin, PAGE + "/" + vote() + "/photos")).satisfies(TextOrder.inOrder("id=\"vote-photo\"", "사진으로 받은 포인트는 회수됩니다.", "name=\"seenA\" value=\"" + photo,
                "data-paid=\"true\"", ">저장</button>")).doesNotContain("id=\"choiceA\"");

        assertThat(change(Map.of("vote", vote(), "photoGoneA", "true", "seenA", photo))).contains("사진을 고쳤습니다.", ">공랭<")
                .doesNotContain("alt=\"공랭 사진\"");
        assertThat(lastAudit("DAILY_VOTE_ADMIN_PHOTO_REMOVE")).containsEntry("target_id", String.valueOf(photo));
        assertThat(points("votep-author")).isEqualTo(100);

        assertThat(change(Map.of("vote", vote()), "filesA")).contains("사진을 고쳤습니다.", "alt=\"공랭 사진\"");
        assertThat(lastAudit("DAILY_VOTE_ADMIN_PHOTO")).containsEntry("target_id", "candidate=" + id + " side=A");
        assertThat(points("votep-author")).as("not theirs").isEqualTo(100);
        assertThat(page(admin, PAGE + "/" + vote() + "/photos")).doesNotContain("data-paid=\"true\"");

        send(admin, PAGE + "/candidates/" + id + "/report", Map.of());
        assertThat(points("votep-author")).as("the whole vote taken down").isZero();
        assertThat(photos()).isZero();
    }

    @Test
    void eachSideHasItsOwnPhotoAndTheBonusGoesOnlyWithTheLastOne() throws Exception {
        sendWithPhoto(member("votep-author"), PAGE + "/candidates", Map.of("choiceA", "공랭", "choiceB", "수랭"), 900, "filesA", "filesB");
        long id = candidate("공랭");
        assertThat(photos()).isEqualTo(2);
        assertThat(page(browser(), PAGE)).satisfies(TextOrder.inOrder("alt=\"공랭 사진\"", "alt=\"수랭 사진\"")).doesNotContain("공랭 vs 수랭 사진");
        hang(id, "votep-one", "votep-two", "votep-three");
        assertThat(points("votep-author")).as("the same as for one").isEqualTo(150);
        assertThat(page(browser(), PAGE)).satisfies(TextOrder.inOrder("id=\"vote-photo\"", "data-side=\"A\"", "data-side=\"B\""));

        change(Map.of("vote", vote(), "photoGoneA", "true", "seenA", photoOf(id, "A")));
        assertThat(points("votep-author")).as("one of theirs is left").isEqualTo(150);
        assertThat(page(browser(), PAGE)).contains("alt=\"수랭 사진\"").doesNotContain("alt=\"공랭 사진\"");
        change(Map.of("vote", vote(), "seenB", photoOf(id, "B")), "filesA", "filesB");
        assertThat(photos()).isEqualTo(2);
        assertThat(points("votep-author")).as("only the administrator's are left").isEqualTo(100);
    }

    /** What an administrator did not see is not taken away: its member changed the photo after the form was opened. */
    @Test
    void anAdministratorChangesOnlyThePhotoTheySaw() throws Exception {
        addWithPhoto("votep-author", "공랭", "수랭");
        long id = candidate("공랭");
        long seen = photoOf(id);
        sendWithPhoto(member("votep-author"), PAGE + "/candidates/" + id + "/edit", Map.of("choiceA", "공랭", "choiceB", "수랭"), 800, "filesA");
        long now = photoOf(id);
        assertThat(change(Map.of("candidate", id, "photoGoneA", "true", "seenA", seen))).contains("그사이 사진이 바뀌었습니다.", "id=\"vote-change\"");
        assertThat(change(Map.of("candidate", id), "filesA")).contains("그사이 사진이 바뀌었습니다.");
        assertThat(photoOf(id)).isEqualTo(now);
        assertThat(change(Map.of("candidate", id, "seenA", now), "filesA")).contains("사진을 고쳤습니다.");
        assertThat(photoOf(id)).isNotEqualTo(now);
        assertThat(photos()).isEqualTo(1);
    }

    /** An administrator's own changes like any member's, words and all, until it is recommended; then only its photos. */
    @Test
    void theFormOpensInTheRowOfWhatIsChanged() throws Exception {
        var admin = admin();
        add(admin, "공랭", "수랭");
        addWithPhoto("votep-author", "산", "바다");
        long own = candidate("공랭");
        long other = candidate("산");
        var edit = PAGE + "/candidates/" + own + "/edit";
        assertThat(page(admin, PAGE)).contains(edit + "?page=1", photosOf(other) + "?page=1").doesNotContain(photosOf(own));
        assertThat(page(admin, edit)).satisfies(TextOrder.inOrder("id=\"vote-row-" + own, "id=\"vote-change\"", "value=\"공랭\"", "id=\"vote-row-" + other))
                .doesNotContain("id=\"vote-new\"");
        assertThat(page(admin, photosOf(other))).satisfies(TextOrder.inOrder("id=\"vote-row-" + other, "id=\"vote-change\"", ">산<", ">바다<", "data-kept="))
                .doesNotContain("id=\"choiceA\"", "data-ask-paid");
        recommend("votep-one", own, true);
        assertThat(page(admin, PAGE)).contains(photosOf(own) + "?page=1").doesNotContain(edit);
        assertThat(get(member("votep-one"), photosOf(other)).statusCode()).isEqualTo(403);
        var gone = get(admin, photosOf(other + 1000));
        assertThat(page(admin, location(gone))).contains("그사이 목록이 바뀌었습니다.");
    }

    @Test
    void oneSideIsChangedWithoutTheOther() throws Exception {
        sendWithPhoto(member("votep-author"), PAGE + "/candidates", Map.of("choiceA", "공랭", "choiceB", "수랭"), 900, "filesA", "filesB");
        long id = candidate("공랭");
        long a = photoOf(id, "A");
        long b = photoOf(id, "B");
        var edit = PAGE + "/candidates/" + id + "/edit";
        sendWithPhoto(member("votep-author"), edit, Map.of("choiceA", "공랭", "choiceB", "수랭"), 800, "filesB");
        assertThat(photoOf(id, "A")).isEqualTo(a);
        assertThat(photoOf(id, "B")).isNotEqualTo(b);
        send(member("votep-author"), edit, Map.of("choiceA", "공랭", "choiceB", "수랭", "photoGoneB", "true"));
        assertThat(photos()).isEqualTo(1);
        assertThat(photoOf(id, "A")).isEqualTo(a);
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
        assertThat(submitMultipart(member("votep-one"), PAGE, PHOTOS, Map.of("candidate", id),
                List.of(new Part("filesA", "a.png", "image/png", png(900, 600)))).statusCode()).isEqualTo(403);
        assertThat(change(Map.of("candidate", id), "filesA")).contains("사진을 고쳤습니다.");
        assertThat(submitForm(member("votep-author"), PAGE, PHOTOS, Map.of("candidate", id, "photoGoneA", "true", "seenA", photoOf(id))).statusCode()).isEqualTo(403);
        assertThat(photos()).isEqualTo(1);
        hang(id, "votep-one", "votep-two", "votep-three");
        assertThat(points("votep-author")).isEqualTo(100);
    }

    @Test
    void aQuestionOfTheStockHasItsPhotoWhileItHangs() throws Exception {
        page(browser(), PAGE);
        assertThat(change(Map.of("vote", vote()), "filesA")).contains("사진을 고쳤습니다.");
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
        assertThat(page(member("votep-one"), PAGE)).doesNotContain(">수정</a>");
        assertThat(page(author, edit)).contains("id=\"vote-change\"", "value=\"공랭\"", ">저장</button>", "data-kept=");
        assertThat(send(member("votep-one"), edit, Map.of("choiceA", "해킹", "choiceB", "수랭"))).contains("이미 걸렸거나 없어진 vs");

        assertThat(send(author, edit, Map.of("choiceA", "바다", "choiceB", "산"))).contains("같은 vs가 이미 있습니다.");
        assertThat(send(author, edit, Map.of("choiceA", "spam.com", "choiceB", "산"))).contains("링크는 넣을 수 없습니다.");
        long first = photoOf(id);
        assertThat(send(author, edit, Map.of("choiceA", "공랭", "choiceB", "일체형 수랭"))).contains("vs를 고쳤습니다.", "공랭 vs 일체형 수랭");
        assertThat(photoOf(id)).as("the photo stays").isEqualTo(first);
        var file = storedName();
        sendWithPhoto(author, edit, Map.of("choiceA", "공랭", "choiceB", "수랭"), 800, "filesA");
        assertThat(photoOf(id)).isNotEqualTo(first);
        assertThat(store.find(file)).isEmpty();
        send(author, edit, Map.of("choiceA", "공랭", "choiceB", "수랭", "photoGoneA", "true"));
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
                .contains("확인 중인 vs는 고칠 수 없습니다.").doesNotContain("신고받");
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
        assertThat(send(member("votep-author"), PAGE + "/candidates/" + id + "/delete", Map.of())).contains("vs를 지웠습니다.");
        assertThat(number("SELECT count(*) FROM daily_vote_candidates WHERE id = ?", id)).isEqualTo(1);
        assertThat(photos()).isZero();
        assertThat(store.find(file)).isEmpty();
        assertThat(status(PAGE + "/photos/" + photo)).isEqualTo(404);
    }
}
