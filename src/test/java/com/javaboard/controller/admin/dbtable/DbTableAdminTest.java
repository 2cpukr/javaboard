package com.javaboard.controller.admin.dbtable;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.dbtable.TableCatalog;
import com.javaboard.service.dbtable.TableDescriptions;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static com.javaboard.support.TextOrder.inOrder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The DB table screens (super administrators only). H2 has no PostgreSQL catalog, so {@link TableCatalog} is a stand-in
 * here; what it reads from a real one is checked in {@code PostgresFeaturesTest}. Usernames start with "dbt-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DbTableAdminTest extends WebIntegrationTest {

    private static final String PASSWORD = "DbTables!pass1";
    private static final String LIST = "/admin/db-tables";

    @MockitoBean
    private TableCatalog catalog;

    @Autowired
    private List<TableDescriptions> described;

    @BeforeAll
    void seed() {
        members().admin("dbt-super", PASSWORD, AdminRole.SUPER_ADMIN);
        menuAdmin("dbt-admin", PASSWORD);
    }

    @BeforeEach
    void catalog() {
        when(catalog.available()).thenReturn(true);
        when(catalog.databaseBytes()).thenReturn(3_221_225_472L);
        when(catalog.tables()).thenReturn(List.of(
                new TableCatalog.Table("users", false, 0, 21_300L, 4096, 2048),
                new TableCatalog.Table("articles", true, 12, 182_400L, 8_388_608, 4_194_304),
                new TableCatalog.Table("search_logs", false, 26, null, 8192, 8192),
                new TableCatalog.Table("site_made", false, 0, 0L, 0, 0)));
        when(catalog.fields("users")).thenReturn(List.of(
                new TableCatalog.Field("id", "bigint", true, true, null),
                new TableCatalog.Field("username", "character varying(50)", true, false, null),
                new TableCatalog.Field("kind", "character varying(20)", false, false, "'basic'::character varying"),
                new TableCatalog.Field("created_at", "timestamp without time zone", true, false, null)));
        when(catalog.indexes("users")).thenReturn(List.of(
                new TableCatalog.Index("pk_users", "id", true, true, 8192),
                new TableCatalog.Index("uk_users_username", "username", false, true, 16384),
                new TableCatalog.Index("idx_users_created", "created_at, id", false, false, 24576)));
    }

    private String page(String path) throws Exception {
        var response = send(request(path, "dbt-super", PASSWORD).header("Accept", "text/html").GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    @Test
    void theLargestTableComesFirstWithItsPartitionsAsOneLine() throws Exception {
        var page = page(LIST);
        assertThat(page).contains("3GB", "안에 든 내용은 보이지 않습니다", "게시판별 12개", "월별 26개", "182,400", "8MB", "12MB")
                .containsPattern("id=\"db-table-count\"[^>]*>4<");
        assertThat(page).satisfies(inOrder(">articles</a>", ">게시글<", ">search_logs</a>", ">users</a>", ">회원 계정<", ">site_made</a>"));
    }

    @Test
    void aTableIsFoundByItsNameOrDescription() throws Exception {
        assertThat(page(LIST + "?q=USER")).contains(">users</a>").doesNotContain(">articles</a>");
        assertThat(page(LIST + "?q=" + URLEncoder.encode("게시글", StandardCharsets.UTF_8))).contains(">articles</a>", "value=\"게시글\"").doesNotContain(">users</a>");
        assertThat(page(LIST + "?q=nothing-here")).contains("찾은 테이블이 없습니다.");
    }

    @Test
    void oneTableShowsItsFieldsAndIndexes() throws Exception {
        var page = page(LIST + "/users");
        assertThat(page).contains("필드 4", "인덱스 3", "varchar(50)", ">timestamp<", "자동 번호", "&#39;basic&#39;")
                .doesNotContain("character varying", "without time zone", "dbt-super@");
        assertThat(page).satisfies(inOrder("pk_users", "기본 키", "uk_users_username", "중복 불가", "idx_users_created",
                "created_at, id", "24KB"));
    }

    /** A name from the address is only looked for among the tables; the catalog is not asked about any other. */
    @Test
    void aNameThatIsNoTableIsNotFound() throws Exception {
        for (var name : List.of("articles_b3", "no_table", "users%27--", "pg_authid")) {
            assertThat(send(request(LIST + "/" + name, "dbt-super", PASSWORD).header("Accept", "text/html").GET()).statusCode())
                    .as(name).isEqualTo(404);
        }
        verify(catalog, never()).fields(anyString());
    }

    @Test
    void otherAdministratorsAreRefused() throws Exception {
        for (var path : List.of(LIST, LIST + "/users")) {
            assertThat(send(request(path, "dbt-admin", PASSWORD).header("Accept", "text/html").GET()).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void anotherDatabaseSaysSo() throws Exception {
        when(catalog.available()).thenReturn(false);
        assertThat(page(LIST)).contains("PostgreSQL에서만 볼 수 있습니다.").doesNotContain("찾은 테이블이 없습니다.");
    }

    @Test
    void everyTableOfJavaboardIsDescribed() {
        var names = described.stream().flatMap(source -> source.descriptions().keySet().stream()).collect(Collectors.toSet());
        assertThat(jdbcTemplate.queryForList("SELECT LOWER(table_name) FROM information_schema.tables "
                + "WHERE table_schema = 'PUBLIC'", String.class)).isNotEmpty().isSubsetOf(names);
    }
}
