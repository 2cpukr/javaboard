package com.javaboard.controller.message;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Only a message's sender and receiver get its photos, only while it is in their box, and only real pictures are taken.
 * Usernames start with "mps-".
 */
class MessagePhotoSecurityTest extends MessagePhotoWebTest {

    @BeforeAll
    void seed() {
        members(Map.of("mps-from", "사진비밀보낸이", "mps-to", "사진비밀받은이", "mps-other", "사진비밀남"));
    }

    @Test
    void onlyTheTwoSidesGetAPhotoAndOnlyWhileTheyHaveTheMessage() throws Exception {
        var from = member("mps-from");
        var to = member("mps-to");
        var other = member("mps-other");
        sent(from, List.of("사진비밀받은이"), "둘만 보는 사진", photo("비밀.png"));
        long message = messageTo("mps-to", "둘만 보는 사진");
        var address = photoAddress(message);
        assertThat(get(other, address).statusCode()).isEqualTo(404);
        assertThat(get(browser(), address).statusCode()).as("a visitor").isNotEqualTo(200);

        // Another message's photo does not come through one's own message.
        sent(other, List.of("사진비밀보낸이"), "남의 쪽지", photo("남.png"));
        long own = messageTo("mps-from", "남의 쪽지");
        assertThat(get(other, address.replace("/messages/" + message, "/messages/" + own)).statusCode()).isEqualTo(404);

        remove(to, "inbox", message);
        assertThat(get(to, address).statusCode()).as("removed by the receiver").isEqualTo(404);
        assertThat(get(from, address).statusCode()).as("the sender still has it").isEqualTo(200);
    }

    @Test
    void lookingAtAPhotoDoesNotMarkTheMessageRead() throws Exception {
        sent(member("mps-from"), List.of("사진비밀받은이"), "안 연 쪽지", photo("하나.png"));
        long message = messageTo("mps-to", "안 연 쪽지");
        assertThat(get(member("mps-to"), photoAddress(message)).statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE id = ? AND read_at IS NULL", Long.class, message))
                .isEqualTo(1);
    }

    @Test
    void aFileThatIsNoPictureIsRefusedAndNothingIsSentOrKept() throws Exception {
        long before = photos.count();
        var refused = send(member("mps-from"), List.of("사진비밀받은이"), "가짜 그림",
                List.of(photo("진짜.png"), new Part("files", "가짜.png", "image/png", "<script>".getBytes())));
        assertThat(refused.statusCode()).isEqualTo(200);
        assertThat(refused.body()).contains("id=\"files-error\"", "이미지 파일(PNG, JPEG, GIF, WebP)만");
        assertThat(photos.count()).isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM messages WHERE title = '가짜 그림'", Long.class)).isZero();
    }
}
