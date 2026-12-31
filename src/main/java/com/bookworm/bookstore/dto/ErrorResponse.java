package com.bookworm.bookstore.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** The one JSON shape used for every error. Matches the Error schema in docs/openapi.yaml. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(int status, String code, String message, List<FieldError> details) {

    public record FieldError(String field, String message) {
    }

    public static ErrorResponse of(int status, String code, String message) {
        return new ErrorResponse(status, code, message, null);
    }
}
