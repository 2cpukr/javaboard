package com.javaboard.controller.message;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.repository.message.MessagePhotoRepository;
import com.javaboard.service.attachment.AttachmentStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What the tests of messages' photos share: sending them from the message form and looking at what is kept. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class MessagePhotoWebTest extends BoardWebTest {

    private static final String WRITE = "/messages/write";

    @Autowired
    protected MessagePhotoRepository photos;

    @Autowired
    protected AttachmentStore store;

    @AfterEach
    void restoreSettings() {
        siteSettings().restore();
    }

    protected static Part photo(String name) throws Exception {
        return new Part("files", name, "image/png", png(900, 600));
    }

    protected HttpResponse<String> send(HttpClient client, List<String> to, String title, List<Part> parts) throws Exception {
        return submitMultipart(client, WRITE, WRITE, Map.of("recipients", to, "title", title, "content", "사진 보냅니다"), parts);
    }

    /** Sends and expects it taken. */
    protected void sent(HttpClient client, List<String> to, String title, Part... parts) throws Exception {
        var response = send(client, to, title, List.of(parts));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
        assertThat(location(response)).endsWith("/messages/sent?sent=" + to.size());
    }

    protected long messageTo(String username, String title) {
        return jdbcTemplate.queryForObject("SELECT id FROM messages WHERE receiver_id = ? AND title = ?", Long.class,
                Long.valueOf(userId(username)), title);
    }

    /** The photos kept for the message; also its group once the message is gone. */
    protected Long group(long message) {
        return jdbcTemplate.queryForObject("SELECT photo_group_id FROM messages WHERE id = ?", Long.class, message);
    }

    protected String photoAddress(long message) {
        return "/messages/" + message + "/photos/" + photos.findByGroupIdOrderById(group(message)).getFirst().getId();
    }

    protected void remove(HttpClient client, String box, long message) throws Exception {
        assertThat(submitForm(client, "/messages/" + box, "/messages/delete",
                Map.of("ids", String.valueOf(message), "box", box)).statusCode()).isEqualTo(302);
    }
}
