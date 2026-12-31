package com.bookworm.bookstore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Test-only endpoints that fail on purpose, so the error format can be checked. Not part of the API. */
@RestController
class FailingTestController {

    record Body(@NotBlank String name) {
    }

    @PostMapping("/test-errors/validate")
    void validate(@Valid @RequestBody Body body) {
    }

    @GetMapping("/test-errors/boom")
    void boom() {
        throw new IllegalStateException("secret internal detail");
    }
}
