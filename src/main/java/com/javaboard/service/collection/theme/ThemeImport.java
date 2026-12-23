package com.javaboard.service.collection.theme;

import com.javaboard.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * Takes a theme's colours for a member's collection, from the address of a tweakcn.com theme or from pasted code
 * ({@link ThemeColors}). The server only ever opens that one site: the theme's id is taken out of the address and put
 * into the site's own address for it ({@code /r/themes/<id>}), redirects are not followed, and the answer is cut off at
 * {@value #MAX_BYTES} bytes and {@value #TIMEOUT_SECONDS} seconds. Nothing but colours is read from it. Uses no
 * database, so nothing is held while waiting.
 */
@Component
public class ThemeImport {

    static final int MAX_BYTES = 64 * 1024;
    static final int TIMEOUT_SECONDS = 5;
    public static final int MAX_CODE = 20_000;
    private static final Pattern THEME_ADDRESS = Pattern.compile(
            "https://(?:www\\.)?tweakcn\\.com/(?:r/)?themes/([A-Za-z0-9_-]{1,64})(?:\\.json)?/?(?:[?#].*)?");
    static final String OTHER_SITE = "이 주소에서는 색을 가져올 수 없습니다. 지금은 tweakcn.com의 테마 주소만 됩니다. "
            + "다른 사이트는 그곳에서 복사한 테마 코드를 아래에 붙여 넣으세요.";
    static final String NO_COLORS = "이 코드에서 테마 색을 찾지 못했습니다. 테마 화면에서 복사한 코드를 그대로 붙여 넣으세요.";
    static final String NO_ANSWER = "지금은 이 주소에서 색을 가져올 수 없습니다. 잠시 뒤 다시 하거나, 그곳에서 복사한 테마 코드를 아래에 붙여 넣으세요.";

    private final String site;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build();

    /** {@code javaboard.collection.theme-site}: where the themes are asked for (another address in tests only). */
    public ThemeImport(@Value("${javaboard.collection.theme-site:https://tweakcn.com}") String site) {
        this.site = site;
    }

    /** The colours of the theme at a tweakcn.com address; refused (400 on {@code url}) with the reason. */
    public ImportedTheme fromAddress(String address) {
        var typed = address == null ? "" : address.strip();
        var id = THEME_ADDRESS.matcher(typed);
        if (typed.length() > 300 || !id.matches()) {
            throw refused("url", OTHER_SITE);
        }
        var at = site + "/r/themes/" + id.group(1);
        // The themes people make have no extension there, the site's own examples end in .json.
        var colors = fetch(at).or(() -> fetch(at + ".json")).map(this::colors).orElse(List.of());
        if (colors.isEmpty()) {
            throw refused("url", NO_ANSWER);
        }
        return ImportedTheme.of(typed, colors);
    }

    /** The colours in pasted theme code; refused (400 on {@code code}) when there are none. */
    public ImportedTheme fromCode(String code) {
        if (code != null && code.length() > MAX_CODE) {
            throw refused("code", "테마 코드가 너무 깁니다. 색이 들어 있는 부분만 붙여 넣으세요.");
        }
        var colors = code == null ? List.<CollectionPalette>of() : ThemeColors.of(code);
        if (colors.isEmpty()) {
            throw refused("code", NO_COLORS);
        }
        return ImportedTheme.of(null, colors);
    }

    private Optional<String> fetch(String address) {
        var request = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .header("Accept", "application/json").GET().build();
        var answer = http.sendAsync(request, HttpResponse.BodyHandlers.limiting(
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_BYTES));
        try {
            var response = answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return response.statusCode() == 200 ? Optional.of(response.body()) : Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException e) {
            return Optional.empty();
        } finally {
            answer.cancel(true);
        }
    }

    private List<CollectionPalette> colors(String answer) {
        try {
            var vars = json.readTree(answer).path("cssVars");
            return ThemeColors.of(texts(vars.path("light")), texts(vars.path("dark")));
        } catch (JacksonException notJson) {
            return List.of();
        }
    }

    private static Map<String, String> texts(JsonNode vars) {
        var texts = new HashMap<String, String>();
        vars.properties().forEach(entry -> {
            if (entry.getValue().isString()) {
                texts.put(entry.getKey(), entry.getValue().stringValue());
            }
        });
        return texts;
    }

    private static BusinessException refused(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, field, message);
    }
}
