package com.bekob.nutriscan.product;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.common.ServerBusyException;
import com.bekob.nutriscan.config.LimitsProperties;
import com.bekob.nutriscan.nutrition.Per100;

import tools.jackson.databind.JsonNode;

/** Barcode -> product with checked values and ready-made serving amounts. */
@Service
public class ProductService {

    static final String SOURCE = "Open Food Facts";
    /** EAN-8, UPC-A (12), EAN-13 and GTIN-14: digits only. Checked before calling anyone. */
    private static final Pattern BARCODE = Pattern.compile("\\d{8,14}");
    private static final double MAX_AMOUNT = 5000; // LogEntryRequest @DecimalMax("5000")

    private final OpenFoodFactsClient client;
    private final LookupBudget budget;

    public ProductService(OpenFoodFactsClient client, LimitsProperties limits, Clock clock) {
        this.client = client;
        // The same number as the per-IP limit, but counted for all clients together.
        this.budget = new LookupBudget(limits.productLookupsPerMinute(), clock);
    }

    public ProductDto lookup(String barcode) {
        if (barcode == null || !BARCODE.matcher(barcode).matches()) {
            throw new BadInputException("A barcode has 8 to 14 digits.");
        }
        if (!budget.tryUse()) {
            throw new ServerBusyException("Too many barcode lookups this minute (Open Food Facts allows only a few). "
                    + "Try again in a minute.", (int) budget.secondsUntilNextMinute());
        }
        JsonNode product = client.findProduct(barcode).orElseThrow(() ->
                new NotFoundException("This product isn't in Open Food Facts. Photograph the label instead."));
        return toDto(barcode, product);
    }

    /** Open Food Facts "product" object -> our DTO. Package-private and static for tests with real responses. */
    static ProductDto toDto(String barcode, JsonNode p) {
        JsonNode n = p.path("nutriments");
        String unit = "ml".equalsIgnoreCase(text(p, "product_quantity_unit")) ? "ml" : "g";

        Double kj = number(n, "energy-kj_100g");
        if (kj == null) {
            kj = number(n, "energy_100g"); // "energy" is always kJ in Open Food Facts
        }
        Double protein = number(n, "proteins_100g");
        Double carbs = number(n, "carbohydrates_100g");
        Double fat = number(n, "fat_100g");
        EnergyCheck.Result energy = EnergyCheck.check(number(n, "energy-kcal_100g"), kj, protein, carbs, fat, unit);

        String name = firstText(p, "product_name", "product_name_en", "generic_name");
        String brand = text(p, "brands");
        if (brand != null && brand.contains(",")) {
            brand = brand.substring(0, brand.indexOf(',')).strip(); // "Red Bull, Red Bull GmbH" -> first
        }

        return new ProductDto(
                barcode,
                clean(name == null ? "Product " + barcode : name),
                brand == null ? null : clean(brand),
                unit,
                new Per100(energy.kcal(), protein, carbs, fat, number(n, "sugars_100g")),
                kj,
                energy.suggestedKcal(),
                servings(p, unit),
                List.copyOf(energy.warnings()),
                SOURCE);
    }

    /** "1 serving (250 ml)", "Whole pack (500 g)" when known and in the same unit, and always "100 g/ml". */
    static List<ProductDto.Serving> servings(JsonNode p, String unit) {
        List<ProductDto.Serving> list = new ArrayList<>();
        Double serving = number(p, "serving_quantity");
        String servingUnit = text(p, "serving_quantity_unit");
        if (usable(serving) && (servingUnit == null || servingUnit.equalsIgnoreCase(unit))) {
            String label = text(p, "serving_size");
            list.add(new ProductDto.Serving("1 serving (" + (label != null ? label : fmt(serving) + " " + unit) + ")", serving));
        }
        Double pack = number(p, "product_quantity");
        // A can whose serving IS the whole can (Red Bull: 250 = 250) gets one chip, not two equal ones.
        boolean sameAsServing = list.size() == 1 && pack != null && pack.equals(serving);
        if (usable(pack) && !sameAsServing) {
            list.add(new ProductDto.Serving("Whole pack (" + fmt(pack) + " " + unit + ")", pack));
        }
        list.add(new ProductDto.Serving("100 " + unit, 100));
        return List.copyOf(list);
    }

    private static boolean usable(Double amount) {
        return amount != null && amount > 0 && amount <= MAX_AMOUNT;
    }

    /** A number, or null if missing, not a number or negative (junk in community data, code review). */
    private static Double number(JsonNode node, String field) {
        JsonNode v = node.path(field);
        Double d = null;
        if (v.isNumber()) {
            d = v.asDouble();
        } else if (v.isString()) { // some products store numbers as text, e.g. "250"
            try {
                d = Double.parseDouble(v.asString().strip().replace(',', '.'));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return d == null || d < 0 || d.isNaN() || d.isInfinite() ? null : d;
    }

    private static String text(JsonNode node, String field) {
        String s = node.path(field).asString("").strip();
        return s.isEmpty() ? null : s;
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String f : fields) {
            String s = text(node, f);
            if (s != null) {
                return s;
            }
        }
        return null;
    }

    /** Community text: no control characters (the log endpoint rejects them) and at most 200 characters. */
    private static String clean(String s) {
        String c = s.replaceAll("\\p{Cntrl}", " ").strip();
        return c.length() > 200 ? c.substring(0, 200) : c;
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
