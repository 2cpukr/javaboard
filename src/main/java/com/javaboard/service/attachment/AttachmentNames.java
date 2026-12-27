package com.javaboard.service.attachment;

import com.javaboard.dto.common.MisleadingText;
import com.javaboard.service.common.ByteSizes;

/** Names and sizes of attachments as people see them. */
public final class AttachmentNames {

    static final int MAX_LENGTH = 255;

    private AttachmentNames() {
    }

    /**
     * The name an upload is kept and downloaded as: the last part of the sent path, without control characters and
     * what makes it read as another name ({@link MisleadingText}), at most {@value #MAX_LENGTH} characters (the end, with
     * the extension, is kept); "file" when nothing is left.
     */
    public static String clean(String uploaded) {
        var name = uploaded == null ? "" : uploaded;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        var builder = new StringBuilder(name.length());
        name.codePoints().filter(c -> !Character.isISOControl(c)).forEach(builder::appendCodePoint);
        name = MisleadingText.without(builder.toString()).strip();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            return "file";
        }
        return name.length() <= MAX_LENGTH ? name : name.substring(name.length() - MAX_LENGTH);
    }

    /** "512B", "12.3KB", "4.5MB" ({@link ByteSizes#format}). */
    public static String size(long bytes) {
        return ByteSizes.format(bytes);
    }
}
