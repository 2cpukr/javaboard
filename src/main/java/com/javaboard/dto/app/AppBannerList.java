package com.javaboard.dto.app;

import com.javaboard.dto.banner.ShownBanner;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The image banners of one place for the app. */
@Schema(description = "한 위치의 이미지 배너")
public record AppBannerList(List<Item> banners,
                            @Schema(description = "보인 배너를 알리는 주소: POST {seenPath}?i={id}-{slot},… (예: 12-HOME_TOP. 사이트 주소 기준, 본문 없음)")
                            String seenPath) {

    @Schema(description = "배너 하나. imageUrl·clickUrl은 사이트 주소 기준 경로이고, clickUrl(없으면 링크 없음)을 "
            + "브라우저로 열면 클릭을 세고 배너의 링크로 보냄. width·height는 그림의 크기(픽셀)로, 그림이 오기 전에 자리를 "
            + "비워 두는 데 씀(알 수 없으면 null). paid가 true면 돈을 받고 내는 배너라 \"광고\" 표시를 붙임")
    public record Item(Long id, String imageUrl, Integer width, Integer height, String alt, String clickUrl,
                       boolean paid) {
    }

    public static AppBannerList of(List<ShownBanner> shown, String seenPath) {
        return new AppBannerList(shown.stream()
                .map(banner -> new Item(banner.id(), banner.imageUrl(), banner.imageWidth(),
                        banner.imageHeight(), banner.imageAlt(), banner.clickUrl(), banner.paid())).toList(),
                seenPath);
    }
}
