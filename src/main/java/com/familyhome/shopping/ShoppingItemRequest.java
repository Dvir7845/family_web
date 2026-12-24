package com.familyhome.shopping;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ShoppingItemRequest(
        @NotBlank(message = "Product name is required")
                @Size(max = 100, message = "Product name must be at most 100 characters")
                String productName,
        @Min(value = 1, message = "Quantity must be greater than zero")
                @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
                int quantity) {}
