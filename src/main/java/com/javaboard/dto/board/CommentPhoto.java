package com.javaboard.dto.board;

import com.javaboard.service.attachment.AttachmentStore;

/**
 * How a comment's photo is shown on the web.
 *
 * @param width      as it was uploaded
 * @param copyWidth  of its copy at the board's width (the photo itself when it is not wider)
 * @param shownWidth on a wide screen; phones fit the small copy to theirs
 */
public record CommentPhoto(int width, int copyWidth, int shownWidth, int shownHeight) {

    /** Fits the photo's copy in a square of {@code most} pixels, never larger than it is. */
    public static CommentPhoto fit(int width, int height, int boardWidth, int most) {
        int copyWidth = Math.min(width, boardWidth);
        double copyHeight = (double) height * copyWidth / width;
        double scale = Math.min(1, most / Math.max(copyWidth, copyHeight));
        return new CommentPhoto(width, copyWidth, Math.max(1, (int) Math.round(copyWidth * scale)),
                Math.max(1, (int) Math.round(copyHeight * scale)));
    }

    /** There is a copy sharper than the small one. */
    public boolean hasLargerCopy() {
        return copyWidth > AttachmentStore.SMALL_WIDTH;
    }

    /**
     * The pictures a wide screen chooses from: the board-width copy where the small one would be blurred, else both (a sharp
     * screen may take the larger).
     */
    public String sources(String address) {
        return shownWidth > AttachmentStore.SMALL_WIDTH ? address
                : address + "?size=small " + AttachmentStore.SMALL_WIDTH + "w, " + address + " " + copyWidth + "w";
    }
}
