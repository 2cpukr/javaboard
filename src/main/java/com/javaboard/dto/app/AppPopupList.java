package com.javaboard.dto.app;

import com.javaboard.dto.popup.ShownPopup;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The popup notices the app may open now. */
@Schema(description = "지금 열 팝업")
public record AppPopupList(List<Item> popups) {

    @Schema(description = "팝업 하나. key는 팝업을 고치면 바뀜(기기에 둔 '보지 않기'를 key로 기억). 본문은 html(웹편집기) 또는 text. "
            + "clickUrl(없으면 링크 없음)을 브라우저로 열면 클릭을 세고 링크로 보냄. hideDays가 0이면 '보지 않기' 없음. "
            + "열었으면 POST {reportPath}/seen, 보지 않기를 골랐으면 POST {reportPath}/hidden, 본문의 링크를 눌렀으면 POST {reportPath}/clicked (사이트 주소 기준, 본문 없음)")
    public record Item(Long id, String key, String name, String html, String text, String backgroundUrl,
                       String clickUrl, int hideDays, String hideLabel, String reportPath) {
    }

    public static AppPopupList of(List<ShownPopup> shown) {
        return new AppPopupList(shown.stream()
                .map(popup -> new Item(popup.id(), popup.key(), popup.name(), popup.html(),
                        popup.rich() ? null : popup.text(), popup.backgroundUrl(), popup.clickUrl(), popup.hideDays(),
                        popup.hideLabel(), "/popups/" + popup.id())).toList());
    }
}
