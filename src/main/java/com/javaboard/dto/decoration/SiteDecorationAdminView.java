package com.javaboard.dto.decoration;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One decoration in the admin list; a picture it does not have is {@code null}. {@code startsAt}/{@code endsAt} are shown in
 * the service time zone; {@code startsAtInput}/{@code endsAtInput} fill the edit form ({@code yyyy-MM-ddTHH:mm}).
 * {@code status} is LIVE, SCHEDULED, ENDED or OFF; {@code hidden} says why nobody sees a LIVE one ({@code null}: it is seen).
 */
@Schema(description = "명절 장식 항목")
public record SiteDecorationAdminView(Long id, String name, Picture top, Picture topPhone, Picture left, Picture right,
                                      Integer leftDown, Integer leftAcross, Integer rightDown, Integer rightAcross,
                                      String startsAt, String endsAt, String startsAtInput, String endsAtInput,
                                      boolean active, String status, String hidden) {

    @Schema(name = "SiteDecorationPicture", description = "장식 그림의 파일 이름과 주소")
    public record Picture(String file, String url) {
    }
}
