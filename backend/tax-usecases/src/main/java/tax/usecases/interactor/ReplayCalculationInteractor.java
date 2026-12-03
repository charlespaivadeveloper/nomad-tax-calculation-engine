package tax.usecases.interactor;

import tax.domain.model.DomainException;
import tax.domain.model.ErrorCode;
import tax.usecases.boundary.ReplayResult;
import tax.usecases.port.ReplayCalculationUseCase;

import java.util.UUID;

// TAX-009 will implement full replay with divergence detection
public final class ReplayCalculationInteractor implements ReplayCalculationUseCase {

    @Override
    public ReplayResult replay(UUID calculationId, UUID tenantId) throws DomainException {
        throw new DomainException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Replay not available in this release — implemented in TAX-009");
    }
}
