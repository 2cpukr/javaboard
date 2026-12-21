package com.javaboard.dto.board;

import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardPopular;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One board in the board management list.
 *
 * @param ownRules whether the board has permissions of its own; otherwise it follows its group's
 * @param showGlobalNotices lists the site-wide notices (전체 공지) above its own
 * @param useGiveaway authors may add a giveaway (나눔 신청) to their posts
 * @param listUnderPost a post's page shows the board's list under it
 * @param commentPhotos members may put a photo in a comment
 * @param commentVideos members may put a video link in a comment
 */
@Schema(description = "게시판 관리 항목")
public record BoardAdminView(Long id, Long groupId, String groupName, String code, String name, String description,
                             int pageRows, DeletedCommentDisplay deletedCommentDisplay, int sortOrder, boolean active,
                             boolean useRecommend, boolean useDisrecommend, boolean showVotesInList, boolean useReport,
                             boolean usePoll, boolean useScrap, SecretMode secretMode, ListScope listScope, BoardAttachments attachments, BoardEditor editor, NewMark newMark,
                             String skin, String latestSkin, BoardPopular popular, boolean ownRules, String createdAt,
                             boolean showGlobalNotices, boolean useGiveaway, boolean listUnderPost,
                             boolean commentPhotos, boolean commentVideos) {

    /** The per-file limit in whole MB, as the dialog asks for it. */
    public int attachmentMaxMb() {
        return Math.max(1, attachments.maxKb() / 1024);
    }

    /** The editor image limit in whole MB. */
    public int editorImageMaxMb() {
        return Math.max(1, editor.imageMaxKb() / 1024);
    }
}
