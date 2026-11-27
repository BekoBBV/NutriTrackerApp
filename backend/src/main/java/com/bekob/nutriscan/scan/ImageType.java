package com.bekob.nutriscan.scan;

import java.util.Optional;

/**
 * Detects the image format from the file's first bytes ("magic numbers").
 *
 * <p>We don't trust the Content-Type the client sends: a text file renamed to .jpg
 * would claim to be image/jpeg. Checking the bytes is cheap and catches it before
 * we spend AI quota on it.
 */
final class ImageType {

    private ImageType() {
    }

    /** @return the MIME type for JPEG, PNG or WebP, or empty for anything else (HEIC, PDF, text...). */
    static Optional<String> detect(byte[] b) {
        if (b == null || b.length < 12) {
            return Optional.empty();
        }
        // JPEG starts with FF D8 FF
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        // PNG starts with 89 'P' 'N' 'G'
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return Optional.of("image/png");
        }
        // WebP is "RIFF" <4 size bytes> "WEBP"
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of("image/webp");
        }
        return Optional.empty();
    }
}
