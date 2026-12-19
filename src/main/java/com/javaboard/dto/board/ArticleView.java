package com.javaboard.dto.board;

import com.javaboard.dto.common.LinkedText;
import com.javaboard.service.board.skin.SkinFields;

import java.util.List;

/**
 * One post as read.
 *
 * @param contentHtml the HTML of a post written with the web editor, made by the site; {@code null} for a text post
 * @param authorLevel the author's member level, {@code null} once they are gone
 * @param editedAt    when it was last changed, or {@code null} if never
 * @param mine     written by the viewer (who may then edit or delete it)
 * @param canReply the viewer may answer it (permission, not a notice, not too deep)
 * @param previous the post before it in the board's list, or {@code null}
 * @param next     the post after it in the board's list, or {@code null}
 * @param secret   seen only by its author, administrators and board managers
 * @param extras   the values its board skin keeps (label and shown value), only those set
 * @param authorKey the author's public id for the member menu, {@code null} when there is no member to point at
 * @param authorProfile the author shows a profile: the member menu offers "프로필 보기"
 * @param authorBio  the author's profile text shown under the post (addresses as links), {@code null} when none
 * @param authorIcon where the author's nickname icon is shown from (instead of the name), {@code null} for none
 * @param authorGone the author has withdrawn: {@code author} is the nickname they had, the member menu says so
 * @param globalNotice listed on every board that shows site-wide notices (전체 공지)
 */
public record ArticleView(Long id, String title, String content, String contentHtml, String author, Integer authorLevel,
                          String writtenAt, String editedAt,
                          int views, int depth, boolean notice, boolean firstPost, boolean mine, boolean canReply,
                          Neighbour previous, Neighbour next, boolean secret, List<SkinFields.Shown> extras,
                          String authorKey, boolean authorProfile, List<LinkedText.Part> authorBio,
                          String authorIcon, boolean authorGone, boolean globalNotice) {

    public record Neighbour(Long id, String title) {
    }
}
