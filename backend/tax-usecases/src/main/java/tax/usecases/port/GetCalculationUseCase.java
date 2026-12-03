package tax.usecases.port;

import tax.domain.model.DomainException;
import tax.usecases.boundary.CalculationResult;

import java.util.UUID;

public interface GetCalculationUseCase {
    CalculationResult getById(UUID calculationId, UUID tenantId) throws DomainException;
}
