package com.javaboard.service.web;

import com.javaboard.dto.board.ArticleForm;
import com.javaboard.support.FakeShops;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Which short affiliate links are asked about, and what is taken from the answer. */
class ProductLinksTest {

    private final FakeShops shops = new FakeShops();
    private final ProductLinks products = new ProductLinks(shops.site());

    @AfterEach
    void stop() {
        shops.close();
    }

    private String replaced(String text) {
        var form = new ArticleForm("제목", text, false);
        products.replaceIn(form);
        return form.getContent();
    }

    @Test
    void aShortLinkBecomesTheProduct() {
        assertThat(replaced("이거 https://link.coupang.com/a/product입니다\nhttps://link.coupang.com/a/product"))
                .isEqualTo("이거 " + FakeShops.PRODUCT + "입니다\n" + FakeShops.PRODUCT);
        assertThat(shops.asked).as("asked once").containsExactly("/a/product");
        assertThat(replaced("https://s.click.aliexpress.com/e/_again")).isEqualTo("https://ko.aliexpress.com/item/100.html");
        assertThat(replaced("https://amzn.to/disk")).isEqualTo("https://www.amazon.com/dp/B0ABC");
    }

    @Test
    void everyShopsShortHostIsAsked() {
        for (var host : new String[]{"link.coupang.com", "coupa.ng", "s.click.aliexpress.com", "a.aliexpress.com",
                "amzn.to", "amzn.eu", "amzn.asia", "a.co", "LINK.COUPANG.COM"}) {
            shops.asked.clear();
            replaced("https://" + host + "/a/blocked");
            assertThat(shops.asked).as(host).containsExactly("/a/blocked");
        }
    }

    @Test
    void theEditorsDocumentToo() {
        var form = new ArticleForm("제목", "상품", false);
        form.setContentDoc("{\"attrs\":{\"href\":\"https://link.coupang.com/a/product\"},\"text\":\"상품\"}");
        products.replaceIn(form);
        assertThat(form.getContentDoc()).isEqualTo("{\"attrs\":{\"href\":\"" + FakeShops.PRODUCT + "\"},\"text\":\"상품\"}");
    }

    @Test
    void whatTheShopDoesNotExplainStaysAsWritten() {
        for (var path : new String[]{"loop", "away", "like", "inside", "markup", "blocked"}) {
            var link = "https://link.coupang.com/a/" + path;
            assertThat(replaced(link)).as(path).isEqualTo(link);
        }
        assertThat(shops.asked).filteredOn("/a/loop"::equals).hasSize(4);
    }

    @Test
    void otherSitesAreNotAsked() {
        for (var link : new String[]{"https://example.com/a/product", "https://link.coupang.com.example.com/a/product",
                "https://example.com/?to=https:/link.coupang.com/a/product", "https://link.coupang.com:8080/a/product", "https://u@link.coupang.com/a/product"}) {
            assertThat(replaced(link)).isEqualTo(link);
        }
        assertThat(shops.asked).isEmpty();
    }

    @Test
    void aPostFullOfThemAsksOnlyAFew() {
        var text = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            text.append("https://link.coupang.com/a/many").append(i).append('\n');
        }
        replaced(text.toString());
        assertThat(shops.asked).hasSize(ProductLinks.MAX_LINKS);
    }
}
