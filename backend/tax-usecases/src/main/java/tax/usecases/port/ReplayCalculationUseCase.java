package tax.usecases.port;

import tax.domain.model.DomainException;
import tax.usecases.boundary.ReplayResult;

import java.util.UUID;

public interface ReplayCalculationUseCase {
    ReplayResult replay(UUID calculationId, UUID tenantId) throws DomainException;
}
