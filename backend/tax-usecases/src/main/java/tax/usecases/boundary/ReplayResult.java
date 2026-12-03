package tax.usecases.boundary;

import lombok.Builder;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Builder
public record ReplayResult(
        UUID calculationId,
        boolean matchesOriginal,
        String originalEngineVersion,
        String replayEngineVersion,
        List<Divergence> divergences
) {
    public ReplayResult {
        Objects.requireNonNull(calculationId, "calculationId must not be null");
        if (originalEngineVersion == null || originalEngineVersion.isBlank())
            throw new IllegalArgumentException("originalEngineVersion must not be blank");
        if (replayEngineVersion == null || replayEngineVersion.isBlank())
            throw new IllegalArgumentException("replayEngineVersion must not be blank");
        divergences = divergences == null ? List.of() : List.copyOf(divergences);
    }
}
