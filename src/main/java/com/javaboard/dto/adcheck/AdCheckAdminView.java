package com.javaboard.dto.adcheck;

import com.javaboard.dto.ai.AiPromptView;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/**
 * The admin screen AI 광고 글 찾기.
 *
 * @param boards    the boards that are looked at, in display order
 * @param model     which of {@code models} looks at them
 * @param comments  whether comments on them are looked at too
 * @param photos    whether an AI is shown the photos too
 * @param reportScore from which score on a post is reported
 * @param secretScore from which score on it is closed as secret too; 0 for never
 * @param skipDays  how long ago a member joined, and
 * @param skipPosts how much they wrote, for their posts not to be looked at; 0 in either for nobody
 * @param pause     how long what is closed stops its author from writing
 * @param usedToday how many posts and comments an AI was asked about today
 * @param waiting   how many it has not looked at yet and will later
 * @param hasKey    whether an AI that was chosen has its key; without one no post is looked at
 */
public record AdCheckAdminView(List<Place> boards, String model, List<Choice> models, boolean comments, boolean photos, int dailyLimit, int reportScore,
                               int secretScore, int skipDays, int skipPosts, AdPauseView pause, int usedToday, long waiting, boolean hasKey, List<AiPromptView> prompts) {

    public record Place(Long id, String name) {
    }
}
