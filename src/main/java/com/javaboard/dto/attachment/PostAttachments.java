package com.javaboard.dto.attachment;

import com.javaboard.domain.board.ImagePosition;

import java.util.List;

/**
 * A post's attachments for its page: the images above or below the text, the other files in the list under it to
 * download (a picture is only looked at, never offered as a file).
 *
 * @param canDownload whether the viewer may download (otherwise the list says why there are no links)
 */
public record PostAttachments(List<AttachmentView> files, List<AttachmentView> images, ImagePosition imagePosition,
                              boolean canDownload) {

    public static final PostAttachments NONE = new PostAttachments(List.of(), List.of(), ImagePosition.TOP, false);

    public boolean imagesAt(String position) {
        return !images.isEmpty() && imagePosition.name().equals(position);
    }
}
