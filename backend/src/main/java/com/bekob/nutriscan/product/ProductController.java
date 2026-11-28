package com.bekob.nutriscan.product;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Packaged products by barcode (Phase 7). Source: Open Food Facts; no AI involved.
 * Own limits (10 per minute per client AND 10 per minute for the whole server, see {@code LookupBudget}),
 * because Open Food Facts allows 15 product reads per minute per IP and all our lookups come from the one server.
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * Response: name, brand, values per 100 g/ml, the plausibility warnings and serving amounts.
     * 400 if the barcode isn't 8-14 digits, 404 if Open Food Facts doesn't know the product.
     */
    @GetMapping("/{barcode}")
    public ProductDto product(@PathVariable String barcode) {
        return productService.lookup(barcode);
    }
}
