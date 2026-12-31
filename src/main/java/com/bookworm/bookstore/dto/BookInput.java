package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.BookFormat;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Request body to add or change a book. There is no copiesSold or active field. */
public record BookInput(
        @NotNull @Pattern(regexp = "^[0-9]{13}$", message = "must be 13 digits") String isbn,
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 150) String author,
        @NotBlank String description,
        @NotNull @Min(1) Long brandId,
        @NotEmpty List<@NotNull @Min(1) Long> categoryIds,
        @NotBlank @Size(max = 50) String language,
        @NotNull BookFormat format,
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("99999999.99")
        @Digits(integer = 8, fraction = 2) BigDecimal price,
        @NotNull @Min(0) Integer stock,
        @NotNull @Min(0) Integer deliveryDays,
        @NotNull LocalDate launchDate) {
}
