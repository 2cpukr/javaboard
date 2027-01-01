package com.javaboard.db;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.partition.BoardPartitions;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Posts found by what they mean ("AI 답 보기"), on a real PostgreSQL that has pgvector: made in the background of a chosen
 * board's posts, never of secret ones, found under other words, forgotten when a post becomes secret and when its board is turned off or made one of questions. The service that makes the
 * numbers is a small server here. Opt-in like {@link PostgresFeaturesTest}; skipped where pgvector is not installed.
 * Usernames start with "pgv-".
 */
@EnabledIfEnvironmentVariable(named = "JAVABOARD_PG_TEST_URL", matches = ".+")
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.create-schemas=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "javaboard.ai.embedding.interval=200ms"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresPostVectorsTest extends BoardWebTest {

    private static final String SCHEMA = PostgresTestSchema.name();
    private static final HttpServer EMBEDDING = embedding();
    private static final List<String> SENT = new CopyOnWriteArrayList<>();

    @Autowired
    private BoardPartitions partitions;

    @Autowired
    private BoardDirectory directory;

    private Board market;
    private long disk;
    private long secret;

    /** Package-private there ({@code service.answer.PostVectorMaker}). */
    @Autowired
    @Qualifier("postVectorMaker")
    private Object maker;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresTestSchema.register(registry, SCHEMA, SCHEMA + ",public");
        registry.add("javaboard.ai.embedding.url", () -> "http://127.0.0.1:" + EMBEDDING.getAddress().getPort() + "/v1");
    }

    /** Texts about disks point one way, all others another. */
    private static HttpServer embedding() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/embeddings", exchange -> {
                List<String> input = JsonPath.parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).read("$.input");
                SENT.addAll(input);
                var data = new StringBuilder();
                for (int i = 0; i < input.size(); i++) {
                    boolean disk = input.get(i).contains("하드") || input.get(i).contains("HDD");
                    data.append(i == 0 ? "" : ",").append("{\"index\":").append(i).append(",\"embedding\":[")
                            .append(disk ? "1,0.1," : "0.1,1,").append(String.join(",", Collections.nCopies(1022, "0"))).append("]}");
                }
                var body = ("{\"data\":[" + data + "],\"usage\":{\"prompt_tokens\":100}}").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @BeforeAll
    void seed() throws Exception {
        assumeTrue(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pg_extension WHERE extname = 'vector'", Long.class) > 0,
                "this PostgreSQL has no pgvector");
        members(Map.of("pgv-seller", "벡터판매자"));
        members().admin("pgv-admin", PASSWORD, AdminRole.SUPER_ADMIN);
        market = board(openGroup("pgv_group", "벡터 그룹"), "pgv_market", "벡터 장터", true);
        partitions.checkExistingBoards();
        var seller = member("pgv-seller");
        disk = write(seller, market, "8테라 HDD 두 개", "연락 010-1234-5678");
        write(seller, market, "의자 팝니다", "튼튼합니다");
        secret = write(seller, market, "비밀 거래", "둘만 아는 이야기");
        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", secret);
    }

    @AfterAll
    void dropSchema() {
        PostgresTestSchema.drop(jdbcTemplate, SCHEMA);
        EMBEDDING.stop(0);
    }

    private void offered(String to) throws Exception {
        assertThat(sendJson("PUT", "/api/admin/ai-answers/boards", "pgv-admin", PASSWORD,
                "{\"boards\":{\"" + market.getId() + "\":\"" + to + "\"}}").statusCode()).isEqualTo(204);
    }

    private void kept(long posts) throws InterruptedException {
        var giveUp = Instant.now().plusSeconds(10);
        while (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM post_vectors", Long.class) != posts) {
            assertThat(Instant.now()).as("vectors of " + posts + " posts").isBefore(giveUp);
            Thread.sleep(50);
        }
    }

    /** The next run forgets what may not be kept, as one does every half hour. */
    private void cleanNow() {
        ReflectionTestUtils.setField(maker, "cleaned", Instant.EPOCH);
    }

    private void listScope(String scope) {
        jdbcTemplate.update("UPDATE boards SET list_scope = ? WHERE id = ?", scope, market.getId());
        directory.forget();
    }

    private DocumentContext tried(String query) throws Exception {
        var response = sendJson("POST", "/api/admin/ai-answers/try", "pgv-admin", PASSWORD,
                "{\"boardId\":" + market.getId() + ",\"query\":\"" + query + "\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.parse(response.body());
    }

    @Test
    void aPostIsFoundUnderOtherWordsWhileItIsOpen() throws Exception {
        assertThat(tried("하드디스크").read("$.found", List.class)).as("off: words alone").isEmpty();
        offered("ADMINS");
        kept(2);
        assertThat(SENT.stream().collect(Collectors.joining("\n"))).contains("8테라 HDD 두 개\n연락 (전화번호)").doesNotContain("010-1234", "벡터판매자", "비밀 거래", "둘만 아는");

        var found = tried("하드디스크");
        assertThat(found.read("$.found[0].title", String.class)).isEqualTo("8테라 HDD 두 개");
        assertThat(found.read("$.found[0].how", String.class)).isEqualTo("뜻");
        assertThat(found.read("$.found[0].nearness", String.class)).isEqualTo("1.00");
        assertThat(tried("HDD").read("$.found[0].how", String.class)).isEqualTo("낱말, 뜻");
        int sent = SENT.size();
        Thread.sleep(500);
        assertThat(SENT).as("sent once").hasSize(sent);

        jdbcTemplate.update("UPDATE articles SET is_secret = TRUE WHERE id = ?", disk);
        assertThat(tried("하드디스크").read("$.found[*].title", List.class)).as("at once").isEqualTo(List.of("의자 팝니다"));
        cleanNow();
        kept(1);
        jdbcTemplate.update("UPDATE articles SET title = '몰래 고친 HDD', updated_at = updated_at + INTERVAL '1 second' WHERE id = ?", disk);
        Thread.sleep(500);
        assertThat(SENT).as("nothing of a secret post").hasSize(sent);
        jdbcTemplate.update("UPDATE articles SET is_secret = FALSE, title = '8테라 HDD 세 개' WHERE id = ?", disk);
        kept(2);
        assertThat(SENT).as("sent once it is open").hasSize(sent + 1).last().asString().contains("8테라 HDD 세 개");

        var admin = browser();
        login(admin, "pgv-admin", PASSWORD);
        assertThat(page(admin, "/admin/ai-answers")).contains("설치됨", "2개 가운데 2개");
        assertThat(sendJson("POST", "/api/admin/ai-answers/rebuild", "pgv-admin", PASSWORD, "").statusCode()).isEqualTo(204);
        kept(2);

        listScope("OWN");
        kept(0);
        sent = SENT.size();
        write(member("pgv-seller"), market, "문의합니다", "주문이 안 옵니다");
        Thread.sleep(500);
        assertThat(SENT).as("a board of questions now").hasSize(sent);
        listScope("ALL");
        kept(3);
        offered("OFF");
        kept(0);
    }
}
