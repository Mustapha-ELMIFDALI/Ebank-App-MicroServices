package elmifdali.creditservice.dtos;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record NewCreditRequest(
        @NotNull(message = "is required")
        @DecimalMin(value = "1000.00", message = "must be at least 1000 MAD")
        @DecimalMax(value = "2000000.00", message = "must be at most 2000000 MAD")
        @Digits(integer = 7, fraction = 2, message = "must have at most 2 decimals")
        BigDecimal amount,
        @NotNull(message = "is required")
        @Min(value = 3, message = "must be at least 3 months")
        @Max(value = 360, message = "must be at most 360 months")
        Integer durationMonths) {
}
