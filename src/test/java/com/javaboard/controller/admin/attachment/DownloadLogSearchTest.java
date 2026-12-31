package com.javaboard.controller.admin.attachment;

import com.javaboard.domain.attachment.AccessType;
import com.javaboard.domain.attachment.ArticleAttachment;
import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The download history's search of all boards or one: by file name, member (whole nickname or username), or IP address
 * and browser; what the rows show masked cannot be found out part by part. Usernames start with "dlsearch-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DownloadLogSearchTest extends WebIntegrationTest {

    private static final String PASSWORD = "DlSearch!pass1";
    private static final String ADMIN = "dlsearch-admin";
    private static final String MEMBER = "dlsearch-taker";
    private static final String NICKNAME = "내려받기시험회원";
    private static final String IP = "198.51.100.77";
    private static final long BOARD = 986_001L;
    private static final Pattern ROW = Pattern.compile("(dlsearch [a-z_]+\\.pdf)");

    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transaction;
    @Autowired private PasswordEncoder encoder;

    @BeforeAll
    void seed() {
        transaction.executeWithoutResult(status -> {
            var member = save(new User(MEMBER, "x"));
            save(new UserProfile(member, NICKNAME));
            grantAllAdminMenus(save(new AdminUser(save(new User(ADMIN, encoder.encode(PASSWORD))), AdminRole.ADMIN)));
            download("dlsearch plan.pdf", BOARD, member.getId(), IP, "Mozilla/5.0 (Windows NT 10.0) Firefox/144.0");
            download("dlsearch list.pdf", BOARD, null, IP, "Mozilla/5.0 (Windows NT 10.0) Chrome/143.0");
            download("dlsearch plan_b.pdf", BOARD + 1, null, "198.51.100.7", "curl/8.9 dlsearchbot");
            download("dlsearch far.pdf", BOARD, null, "198.51.10.9", "curl/8.9 dlsearchbot");
        });
    }

    @Test
    void theFileNameIsFoundByAnyPart() throws Exception {
        assertThat(found("field=file&value=" + encoded("dlsearch .pdf"))).containsExactly("dlsearch far.pdf", "dlsearch plan_b.pdf",
                "dlsearch list.pdf", "dlsearch plan.pdf");
        assertThat(found("field=file&value=" + encoded("PLAN dlsearch"))).containsExactly("dlsearch plan_b.pdf", "dlsearch plan.pdf");
        assertThat(found("field=file&value=" + encoded("dlsearch%list"))).as("wildcards are plain characters").isEmpty();
    }

    @Test
    void aMemberIsFoundOnlyByTheWholeNicknameOrUsername() throws Exception {
        assertThat(found("field=member&value=" + encoded(NICKNAME))).containsExactly("dlsearch plan.pdf");
        assertThat(found("field=member&value=" + MEMBER)).containsExactly("dlsearch plan.pdf");
        assertThat(found("field=member&value=" + encoded("내려받기"))).isEmpty();
        assertThat(found("field=member&value=dlsearch-tak")).isEmpty();
    }

    @Test
    void anAddressIsFoundWholeOrByTheNumbersTheRowShows() throws Exception {
        assertThat(found("field=origin&value=" + IP)).containsExactly("dlsearch list.pdf", "dlsearch plan.pdf");
        assertThat(found("field=origin&value=198.51.100")).containsExactly("dlsearch plan_b.pdf", "dlsearch list.pdf", "dlsearch plan.pdf");
        assertThat(found("field=origin&value=198.51.100.7")).as("not the start of .77").containsExactly("dlsearch plan_b.pdf");
        assertThat(found("field=origin&value=198.51.1")).as("not a part of a number").isEmpty();
        assertThat(found("field=origin&value=51.100.77")).isEmpty();
    }

    @Test
    void theBrowserIsFoundByAnyPartAndTheBoardStillCounts() throws Exception {
        assertThat(found("field=origin&value=dlsearchBOT")).containsExactly("dlsearch far.pdf", "dlsearch plan_b.pdf");
        assertThat(found("field=origin&value=" + encoded("198.51.100 dlsearchbot"))).containsExactly("dlsearch plan_b.pdf");
        assertThat(found("field=member&value=" + MEMBER + "&board=" + (BOARD + 1))).isEmpty();
        assertThat(found("field=file&value=dlsearch&board=" + (BOARD + 1))).containsExactly("dlsearch plan_b.pdf");
    }

    @Test
    void whatIsFoundStaysMaskedAndThePageLinksKeepTheSearch() throws Exception {
        assertThat(screen("field=file&value=" + encoded("dlsearch plan.pdf"))).contains("<span class=\"download-total\">", "198.51.100.*", "/personal")
                .doesNotContain(NICKNAME, MEMBER, IP);
        transaction.executeWithoutResult(status -> {
            for (int i = 0; i < 101; i++) {
                download("dlpaged.pdf", BOARD, null, IP, "agent");
            }
        });
        try {
            assertThat(screen("board=" + BOARD + "&field=file&value=dlpaged")).contains(
                    "board=" + BOARD + "&amp;field=file&amp;value=dlpaged&amp;page=2");
        } finally {
            transaction.executeWithoutResult(status -> entityManager.createQuery(
                    "delete from AttachmentDownload d where d.fileName = 'dlpaged.pdf'").executeUpdate());
        }
    }

    /** The files of the rows shown, in order (without what the form repeats). */
    private List<String> found(String query) throws Exception {
        return ROW.matcher(screen(query).replaceAll("value=\"[^\"]*\"", "")).results().map(match -> match.group(1)).toList();
    }

    private String screen(String query) throws Exception {
        var page = send(request("/admin/attachment-downloads?" + query, ADMIN, PASSWORD).header("Accept", "text/html"));
        assertThat(page.statusCode()).isEqualTo(200);
        return page.body();
    }

    private static String encoded(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private void download(String fileName, long board, Long member, String ip, String agent) {
        var file = Mockito.mock(ArticleAttachment.class);
        Mockito.when(file.getId()).thenReturn(986_101L);
        Mockito.when(file.getArticleId()).thenReturn(986_102L);
        Mockito.when(file.getOriginalName()).thenReturn(fileName);
        save(new AttachmentDownload(file, board, AccessType.DOWNLOAD, member, ip, agent));
    }

    private <T> T save(T entity) {
        entityManager.persist(entity);
        return entity;
    }
}
