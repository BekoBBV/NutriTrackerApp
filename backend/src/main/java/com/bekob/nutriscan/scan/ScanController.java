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
 * <p>Every response says which Cloudflare Workers AI model(s) produced it.
 */
@RestController
@RequestMapping("/api/scan")
public class ScanController {

    private final LabelScanService labelScanService;
    private final MealScanService mealScanService;

    public ScanController(LabelScanService labelScanService, MealScanService mealScanService) {
        this.labelScanService = labelScanService;
        this.mealScanService = mealScanService;
    }

    /**
     * Reads a nutrition label photo with a Cloudflare vision model.
     *
     * <p>Request: multipart/form-data with a file part named {@code image} (JPEG, PNG or WebP, max 5 MB).
     * <br>Response: per-100 g/ml values, the model ID, and warnings.
     */
    @PostMapping(path = "/label", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LabelScanDto scanLabel(@RequestParam("image") MultipartFile image) throws IOException {
        Image img = validImage(image);
        return labelScanService.scanLabel(img.bytes(), img.mimeType());
    }

    /**
     * Recognizes the foods on a meal photo: Cloudflare vision model (foods + estimated grams),
     * then Cloudflare text model (USDA search terms). No calories: those come from
     * {@code POST /api/nutrition/calculate} after the user confirms the list.
     *
     * <p>Request: multipart/form-data with a file part named {@code image}.
     * <br>Response: items, both model IDs, and warnings.
     */
    @PostMapping(path = "/meal", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MealScanDto scanMeal(@RequestParam("image") MultipartFile image) throws IOException {
        Image img = validImage(image);
        return mealScanService.scanMeal(img.bytes(), img.mimeType());
    }

    /** A non-empty file that really is an image (checked by its bytes, not by what the client claims). */
    private static Image validImage(MultipartFile image) throws IOException {
        if (image.isEmpty()) {
            throw new BadInputException("The uploaded image is empty.");
        }
        byte[] bytes = image.getBytes();
        String mimeType = ImageType.detect(bytes).orElseThrow(() -> new BadInputException(
                "Unsupported image format. Please upload a JPEG, PNG or WebP photo (iPhone HEIC is not supported)."));
        return new Image(bytes, mimeType);
    }

    private record Image(byte[] bytes, String mimeType) {
    }
}
