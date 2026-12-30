package com.javaboard.dto.board;

import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.BoardEditor;
import com.javaboard.domain.board.BoardPopular;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.domain.board.DeletedCommentDisplay;
import com.javaboard.domain.board.NewMark;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.stream.Collectors;

/**
 * One board in the board management list.
 *
 * @param ownRules whether the board has permissions of its own; otherwise it follows its group's
 * @param showGlobalNotices lists the site-wide notices (전체 공지) above its own
 * @param useGiveaway authors may add a giveaway (추첨) to their posts
 * @param listUnderPost a post's page shows the board's list under it
 * @param photoFilter the list offers "사진 글만"
 * @param findAds an AI looks for advertisements among its new posts
 * @param commentPhotos members may put a photo in a comment
 * @param commentVideos members may put a video link in a comment
 * @param secretCommentsShared a post's author and whoever a reply answers see new secret comments too
 * @param secretPostsShared who commented on a post still sees it once its author makes it secret
 * @param editLockComments with this many comments of others, authors do not edit a post; 0 for never
 * @param deleteLockComments with this many comments of others, authors do not delete a post; 0 for never
 * @param authorClosesComments authors may close the comments of their own posts
 * @param closeCommentsFrom how many comments of others a post needs for that; 0 for any
 * @param useCollection members may put their posts here in their 내 글 모음
 * @param categories the board's categories in their order, also while it does not use them
 */
@Schema(description = "게시판 관리 항목")
public record BoardAdminView(Long id, Long groupId, String groupName, String code, String name, String description,
                             int pageRows, DeletedCommentDisplay deletedCommentDisplay, int sortOrder, boolean active,
                             boolean useRecommend, boolean useDisrecommend, boolean showVotesInList, boolean useReport,
                             boolean usePoll, boolean useScrap, SecretMode secretMode, ListScope listScope, BoardAttachments attachments, BoardEditor editor, NewMark newMark,
                             String skin, String latestSkin, BoardPopular popular, boolean ownRules, String createdAt,
                             boolean showGlobalNotices, boolean useGiveaway, boolean listUnderPost, boolean photoFilter, boolean findAds,
                             boolean commentPhotos, boolean commentVideos, boolean secretCommentsShared, boolean secretPostsShared, int editLockComments, int deleteLockComments, boolean authorClosesComments, int closeCommentsFrom, boolean useCollection,
                             CategoryMode categoryMode, List<CategoryView> categories) {

    /** The categories as the dialog's hidden field keeps them: a line each, "id", a tab and the name. */
    public String categoryLines() {
        return categories.stream().map(category -> category.id() + "\t" + category.name()).collect(Collectors.joining("\n"));
    }

    /** The per-file limit in whole MB, as the dialog asks for it. */
    public int attachmentMaxMb() {
        return Math.max(1, attachments.maxKb() / 1024);
    }

    /** The editor image limit in whole MB. */
    public int editorImageMaxMb() {
        return Math.max(1, editor.imageMaxKb() / 1024);
    }
}
