package tax.adapters.web;

import lombok.Builder;

import java.util.List;

@Builder
public record ReplayResponse(
        String calculationId,
        boolean matchesOriginal,
        String originalEngineVersion,
        String replayEngineVersion,
        List<DivergenceDto> divergences
) {}
