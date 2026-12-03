package tax.adapters.web;

import org.springframework.stereotype.Component;
import tax.domain.model.TaxComponent;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.boundary.Divergence;
import tax.usecases.boundary.ReplayResult;

import java.math.RoundingMode;

@Component
final class CalculationResponseMapper {

    CalculationResponse toResponse(CalculationResult result) {
        return CalculationResponse.builder()
                .calculationId(result.calculationId().toString())
                .status(result.status().name())
                .currency(result.currency().name())
                .components(result.components().stream()
                        .map(this::toComponentDto)
                        .toList())
                .totalTax(result.totalTax().amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString())
                .ruleVersionId(result.ruleVersionId().toString())
                .engineVersion(result.engineVersion())
                .simulationContext(result.simulationContext().name())
                .inputCanonicalHash(result.inputCanonicalHash())
                .build();
    }

    ReplayResponse toReplayResponse(ReplayResult result) {
        return ReplayResponse.builder()
                .calculationId(result.calculationId().toString())
                .matchesOriginal(result.matchesOriginal())
                .originalEngineVersion(result.originalEngineVersion())
                .replayEngineVersion(result.replayEngineVersion())
                .divergences(result.divergences().stream()
                        .map(this::toDivergenceDto)
                        .toList())
                .build();
    }

    private TaxComponentDto toComponentDto(TaxComponent c) {
        return TaxComponentDto.builder()
                .taxType(c.taxType().name())
                .taxableBase(c.taxableBase().setScale(4, RoundingMode.UNNECESSARY).toPlainString())
                .rate(c.rate().setScale(9, RoundingMode.UNNECESSARY).toPlainString())
                .amount(c.amount().amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString())
                .build();
    }

    private DivergenceDto toDivergenceDto(Divergence d) {
        return DivergenceDto.builder()
                .field(d.field())
                .original(d.original())
                .replay(d.replay())
                .build();
    }
}
