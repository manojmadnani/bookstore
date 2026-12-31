package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Brand;

public record BrandResponse(Long id, String name) {

    public static BrandResponse from(Brand brand) {
        return new BrandResponse(brand.getId(), brand.getName());
    }
}
