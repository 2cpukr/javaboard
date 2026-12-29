package com.javaboard.service.board.comment;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.CommentPhoto;
import com.javaboard.repository.board.CommentImageRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** How large comments' photos are on wide screens: at most the site setting {@value #KEY}, both ways. */
@Component
public class CommentPhotoSizes implements SiteSettingDefinitions {

    public static final String KEY = "comment.photo_max_size";
    private static final NumberSetting SETTING = new NumberSetting(KEY, 480, 200, 1000);

    private final CachedSetting<Integer> setting;
    private final CommentImageRepository images;

    CommentPhotoSizes(SettingCache settings, CommentImageRepository images) {
        this.setting = settings.number(SETTING);
        this.images = images;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "PC 화면에서 댓글 사진의 최대 크기 (px, 200~1000). 너비와 높이 모두 이 크기까지 보이고, 줄어든 사진은 누르면 크게 보입니다. 휴대폰 화면은 바뀌지 않습니다.",
                "댓글 사진의 최대 크기는 200~1000 사이의 정수로 입력하세요."));
    }

    /** Of these photos of the board's comments (id to size); asks nothing when there are none. */
    Map<Long, CommentPhoto> of(Board board, Collection<Long> imageIds) {
        var sizes = new HashMap<Long, CommentPhoto>();
        if (!imageIds.isEmpty()) {
            int boardWidth = board.getAttachments().imageWidth();
            int most = setting.get();
            images.findSizes(imageIds).forEach(row -> sizes.put((Long) row[0],
                    CommentPhoto.fit((Integer) row[1], (Integer) row[2], boardWidth, most)));
        }
        return sizes;
    }
}
