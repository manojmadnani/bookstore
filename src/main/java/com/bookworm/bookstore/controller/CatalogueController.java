package com.bookworm.bookstore.controller;

import com.bookworm.bookstore.dto.BrandResponse;
import com.bookworm.bookstore.dto.CategoryResponse;
import com.bookworm.bookstore.service.CatalogueService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@SecurityRequirements
public class CatalogueController {

    private final CatalogueService catalogue;

    public CatalogueController(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return catalogue.listCategories();
    }

    @GetMapping("/brands")
    public List<BrandResponse> brands() {
        return catalogue.listBrands();
    }
}
