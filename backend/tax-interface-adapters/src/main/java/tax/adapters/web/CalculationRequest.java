package tax.adapters.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.LocalDate;

@Builder
@JsonIgnoreProperties(ignoreUnknown = false)
public record CalculationRequest(

        @NotBlank @Size(max = 255)
        String operationId,

        @NotNull @PastOrPresent
        LocalDate operationDate,

        @NotBlank
        String currency,

        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z0-9_]+",
                message = "classificationCode must match [A-Z0-9_]+")
        String classificationCode,

        @NotBlank @Pattern(regexp = "(0|[1-9][0-9]*)([.][0-9]{1,4})?",
                message = "taxableBase must be a positive decimal with at most 4 decimal places")
        String taxableBase,

        @NotBlank
        String simulationContext
) {}
