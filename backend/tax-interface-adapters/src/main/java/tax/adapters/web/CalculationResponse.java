package tax.adapters.web;

import lombok.Builder;

import java.util.List;

@Builder
public record CalculationResponse(
        String calculationId,
        String status,
        String currency,
        List<TaxComponentDto> components,
        String totalTax,
        String ruleVersionId,
        String engineVersion,
        String simulationContext,
        String inputCanonicalHash
) {}
