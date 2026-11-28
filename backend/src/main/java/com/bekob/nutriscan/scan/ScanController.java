package com.bekob.nutriscan.scan;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bekob.nutriscan.common.BadInputException;

import jakarta.validation.Valid;

/**
 * AI scanning endpoints: photos or a typed description go in, structured food data comes out.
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
     * then Cloudflare text model (USDA search terms, and which real USDA entry fits each food).
     * No calories: those come from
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

    /**
     * Turns a typed description ("two eggs and a banana") into the same food list as a meal photo:
     * Cloudflare text model (foods + estimated grams, USDA search terms, USDA pick). No calories.
     * Replaces the planned voice input (Berk's decision, Phase 6).
     *
     * <p>Request: JSON {@code {"text": "..."}}, max 300 characters.
     * <br>Response: same shape as {@code /meal}; {@code models.vision} is null, {@code models.text} is set.
     */
    @PostMapping(path = "/text", consumes = MediaType.APPLICATION_JSON_VALUE)
    public MealScanDto describeMeal(@Valid @RequestBody DescribeMealRequest request) {
        return mealScanService.describeMeal(request.text().strip());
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
