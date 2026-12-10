package elmifdali.creditservice.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DecisionRequest(
        @NotNull(message = "is required") Decision decision,
        @NotBlank(message = "is required") @Size(max = 500, message = "must have at most 500 characters") String reason) {

    public enum Decision { ACCEPTED, REFUSED }
}
