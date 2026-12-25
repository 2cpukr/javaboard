package com.javaboard.dto.popup;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One popup in the popup list. {@code startsAt}/{@code endsAt} are shown in the service time zone; {@code status} is
 * LIVE, SCHEDULED, ENDED or OFF (switched off).
 */
@Schema(description = "팝업 관리 항목")
public record PopupAdminView(Long id, String name, String type, String typeLabel, String placementLabel,
                             String audienceLabel, int width, int height, Integer positionTop, Integer offsetX,
                             String formatLabel, int hideDays, String startsAt, String endsAt, int sortOrder,
                             boolean active, String status) {
}
