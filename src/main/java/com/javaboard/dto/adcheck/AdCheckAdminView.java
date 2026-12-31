package com.javaboard.dto.adcheck;

import com.javaboard.dto.ai.AiPromptView;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/**
 * The admin screen AI 광고 글 찾기.
 *
 * @param boards    the boards that are looked at, in display order
 * @param model     which of {@code models} looks at them
 * @param reportScore from which score on a post is reported
 * @param secretScore from which score on it is closed as secret too; 0 for never
 * @param usedToday how many posts an AI was asked about today
 * @param hasKey    whether an AI that was chosen has its key; without one no post is looked at
 */
public record AdCheckAdminView(List<Place> boards, String model, List<Choice> models, int dailyLimit, int reportScore, int secretScore, int usedToday, boolean hasKey, List<AiPromptView> prompts) {

    public record Place(Long id, String name) {
    }
}
