package com.bekob.nutriscan.scan;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bekob.nutriscan.common.BadInputException;

/**
 * AI scanning endpoints: photos (and later voice) go in, structured food data comes out.
 *
 * <p>Every response says which Cloudflare Workers AI model produced it ({@code model} field).
 */
@RestController
@RequestMapping("/api/scan")
public class ScanController {

    private final LabelScanService labelScanService;

    public ScanController(LabelScanService labelScanService) {
        this.labelScanService = labelScanService;
    }

    /**
     * Reads a nutrition label photo with a Cloudflare vision model.
     *
     * <p>Request: multipart/form-data with a file part named {@code image} (JPEG, PNG or WebP, max 5 MB).
     * <br>Response: per-100 g/ml values, the model ID, and warnings.
     */
    @PostMapping(path = "/label", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LabelScanDto scanLabel(@RequestParam("image") MultipartFile image) throws IOException {
        // 1. Validate: a non-empty file that really is an image (checked by its bytes).
        if (image.isEmpty()) {
            throw new BadInputException("The uploaded image is empty.");
        }
        byte[] bytes = image.getBytes();
        String mimeType = ImageType.detect(bytes).orElseThrow(() -> new BadInputException(
                "Unsupported image format. Please upload a JPEG, PNG or WebP photo (iPhone HEIC is not supported)."));

        // 2. Let the service run the AI and checks. 3. Return the DTO (includes the model ID).
        return labelScanService.scanLabel(bytes, mimeType);
    }
}
