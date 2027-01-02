package com.homeification.service.shared;

/** What a file really is, read from its first bytes, whatever its name says. */
public final class FileKind {

    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";
    public static final String WEBP = "image/webp";
    public static final String PDF = "application/pdf";

    /** A photo or a document can be 5 MB at most. */
    public static final int LARGEST_BYTES = 5 * 1024 * 1024;

    private FileKind() {
    }

    /** The kind of file these bytes are, or nothing when it is none of the four kinds we keep. */
    public static String of(byte[] content) {
        if (starts(content, 0xFF, 0xD8, 0xFF)) {
            return JPEG;
        }
        if (starts(content, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return PNG;
        }
        if (starts(content, 'R', 'I', 'F', 'F') && content.length >= 12
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return WEBP;
        }
        if (starts(content, '%', 'P', 'D', 'F', '-')) {
            return PDF;
        }
        return null;
    }

    public static boolean isPhoto(String contentType) {
        return JPEG.equals(contentType) || PNG.equals(contentType) || WEBP.equals(contentType);
    }

    private static boolean starts(byte[] content, int... first) {
        if (content == null || content.length < first.length) {
            return false;
        }
        for (int i = 0; i < first.length; i++) {
            if ((content[i] & 0xFF) != first[i]) {
                return false;
            }
        }
        return true;
    }
}
