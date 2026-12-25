package com.javaboard.service.editor;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What a document's HTML needs from outside it: the images of the post (by id, with the address and the size shown;
 * an image that is not the post's is left out). {@code firstImageDrawn} is set by the first image drawn, which is
 * fetched at once (it is usually at the top of the page; later images load as they come into view). {@code sideBySide}
 * is how many images share the line of the one being drawn; 0 when it stands on its own.
 */
public record RenderContext(Map<Long, ImageView> images, AtomicBoolean firstImageDrawn, int sideBySide) {

    public RenderContext(Map<Long, ImageView> images) {
        this(images, new AtomicBoolean(), 0);
    }

    /** The same for images that stand side by side, this many in a line. */
    public RenderContext sideBySide(int images) {
        return new RenderContext(this.images, firstImageDrawn, images);
    }

    /** An image as shown: its address and the size at most the board's width. */
    public record ImageView(String url, int width, int height) {
    }

    public static final RenderContext NONE = new RenderContext(Map.of());

    public Optional<ImageView> image(Long id) {
        return Optional.ofNullable(images.get(id));
    }

    /** True for the first image drawn with this context only. */
    public boolean firstImage() {
        return !firstImageDrawn.getAndSet(true);
    }
}
