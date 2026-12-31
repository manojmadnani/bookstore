package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.BrandResponse;
import com.bookworm.bookstore.dto.CategoryResponse;
import com.bookworm.bookstore.repository.BrandRepository;
import com.bookworm.bookstore.repository.CategoryRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class CatalogueService {

    private final CategoryRepository categories;
    private final BrandRepository brands;

    public CatalogueService(CategoryRepository categories, BrandRepository brands) {
        this.categories = categories;
        this.brands = brands;
    }

    public List<CategoryResponse> listCategories() {
        return categories.findAll(Sort.by("name")).stream().map(CategoryResponse::from).toList();
    }

    public List<BrandResponse> listBrands() {
        return brands.findAll(Sort.by("name")).stream().map(BrandResponse::from).toList();
    }
}
