package tax.adapters.web;

import lombok.Builder;

@Builder
public record TaxComponentDto(
        String taxType,
        String taxableBase,
        String rate,
        String amount
) {}
