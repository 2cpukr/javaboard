package com.javaboard.service.video;

import com.javaboard.dto.board.VideoLink;
import com.javaboard.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Finds the video behind the short address TikTok's phone app shares ({@link VideoLink#shortAddress}): it holds no
 * video number, so TikTok is asked where it leads and only that answer's {@code Location} is read. The server only ever
 * asks TikTok's own hosts, at an address written anew from the code; an answer leading anywhere else is not followed.
 * Nothing about the member is sent. At most {@value #MAX_HOPS} questions, {@value #TIMEOUT_SECONDS} seconds each,
 * {@value #MAX_AT_ONCE} addresses at once. Uses no database: call it outside a transaction.
 */
@Component
public class TiktokShortLinks {

    static final int MAX_HOPS = 3;
    static final int TIMEOUT_SECONDS = 4;
    static final int MAX_AT_ONCE = 8;
    static final String NOT_A_LINK = "틱톡 동영상 주소가 아닙니다.";
    static final String NO_VIDEO = "이 틱톡 주소에서 동영상을 찾지 못했습니다. 지워졌거나 동영상이 아닐 수 있습니다.";
    static final String NO_ANSWER = "지금은 틱톡의 짧은 주소를 읽을 수 없습니다. 잠시 후 다시 시도하세요.";

    private final String site;
    private final Semaphore asking = new Semaphore(MAX_AT_ONCE);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS)).build();

    /** {@code javaboard.video.tiktok-site}: asked in place of TikTok's hosts (in tests only). */
    public TiktokShortLinks(@Value("${javaboard.video.tiktok-site:}") String site) {
        this.site = site;
    }

    /** The TikTok video at a full or short address; refused (400 on {@code field}) with the reason. */
    public VideoLink video(String address, String field) {
        var video = VideoLink.parse(address).filter(link -> link.site() == VideoLink.Site.TIKTOK);
        if (video.isPresent()) {
            return video.get();
        }
        var next = VideoLink.shortAddress(address).orElseThrow(() -> refused(field, NOT_A_LINK));
        if (!asking.tryAcquire()) {
            throw refused(field, NO_ANSWER);
        }
        try {
            return follow(next, field);
        } finally {
            asking.release();
        }
    }

    private VideoLink follow(URI start, String field) {
        var next = start;
        for (int hop = 0; hop < MAX_HOPS; hop++) {
            var response = ask(next).orElseThrow(() -> refused(field, NO_ANSWER));
            if (response.statusCode() == 429 || response.statusCode() >= 500) {
                throw refused(field, NO_ANSWER);
            }
            // What follows the video's path (who shared it, from which phone) is dropped here.
            var leads = response.headers().firstValue("Location").map(to -> to.replaceFirst("[?#].*$", "")).orElse("");
            var video = VideoLink.parse(leads).filter(link -> link.site() == VideoLink.Site.TIKTOK);
            if (video.isPresent()) {
                return video.get();
            }
            next = VideoLink.shortAddress(leads).orElseThrow(() -> refused(field, NO_VIDEO));
        }
        throw refused(field, NO_VIDEO);
    }

    private Optional<HttpResponse<Void>> ask(URI address) {
        var at = site.isEmpty() ? address : URI.create(site + address.getPath());
        var answer = http.sendAsync(HttpRequest.newBuilder(at).timeout(Duration.ofSeconds(TIMEOUT_SECONDS)).GET().build(),
                HttpResponse.BodyHandlers.discarding());
        try {
            return Optional.of(answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException e) {
            return Optional.empty();
        } finally {
            answer.cancel(true);
        }
    }

    private static BusinessException refused(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, field, message);
    }
}
