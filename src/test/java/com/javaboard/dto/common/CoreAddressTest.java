package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** What is taken out of the addresses members write: marks of who sent the reader or who is paid, and nothing the page needs. */
class CoreAddressTest {

    @Test
    void marksGoAndThePageStays() {
        Map.ofEntries(
                Map.entry("https://news.example.com/a?id=123&utm_source=kakao&utm_medium=x&fbclid=abc", "https://news.example.com/a?id=123"),
                Map.entry("https://news.example.com/a?utm_source=kakao#c3", "https://news.example.com/a#c3"),
                Map.entry("https://news.example.com?gclid=1", "https://news.example.com"),
                Map.entry("https://smartstore.naver.com/shop/products/1?NaPm=ct%3Dx&n_media=27758&n_query=ssd", "https://smartstore.naver.com/shop/products/1"),
                Map.entry("https://www.coupang.com/vp/products/76?itemId=1&vendorItemId=2&src=1032001&lptag=AF123&traceid=V0", "https://www.coupang.com/vp/products/76?itemId=1&vendorItemId=2"),
                Map.entry("https://www.amazon.com/Some-Disk/dp/B0ABC/ref=sr_1_3?tag=me-20&crid=2&th=1", "https://www.amazon.com/Some-Disk/dp/B0ABC?th=1"),
                Map.entry("https://ko.aliexpress.com/item/100.html?spm=a2g&aff_fcid=1&sku_id=7", "https://ko.aliexpress.com/item/100.html?sku_id=7"),
                Map.entry("https://www.google.com/search?q=nas&sca_esv=1&ei=2&ved=3", "https://www.google.com/search?q=nas"),
                Map.entry("https://youtu.be/abc?si=xyz&t=30", "https://youtu.be/abc?t=30")
        ).forEach((written, stored) -> assertThat(CoreAddress.of(written)).isEqualTo(stored));
    }

    @Test
    void whatMayBeNeededStays() {
        for (var kept : new String[]{"https://example.com/?ref=main&tag=ssd&s=nas&si=1", "https://example.com/a?", "https://example.com/a?x&y=&&z",
                "https://notcoupang.com/vp/products/1?q=1", "https://coupang.com.example.com/vp/products/1?q=1", "https://link.coupang.com/a/abc",
                "https://example.com/a?url=https://b.example.com/?utm=1", "http://"}) {
            assertThat(CoreAddress.of(kept)).isEqualTo(kept);
        }
    }

    @Test
    void onlyTheAddressesOfATextChange() {
        assertThat(CoreAddress.in("앞 https://example.com/a?fbclid=1을 보세요.\n?utm_source=x 는 글\r\n(https://example.com/b?id=1&gclid=2)"))
                .isEqualTo("앞 https://example.com/a을 보세요.\n?utm_source=x 는 글\r\n(https://example.com/b?id=1)");
        assertThat(CoreAddress.in(null)).isNull();
    }

    @Test
    void aTextFullOfAddressesIsReadOnce() {
        var text = ("https://a.example.com/x?" + "utm_a=1&b=2&".repeat(200) + " ").repeat(80);
        assertTimeout(Duration.ofSeconds(3), () -> CoreAddress.in(text));
        assertTimeout(Duration.ofSeconds(3), () -> CoreAddress.in("https://" + "a.".repeat(100_000) + "?x"));
    }
}
