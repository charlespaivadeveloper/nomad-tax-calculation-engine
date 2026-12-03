package tax.usecases.port;

import tax.domain.model.DomainException;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.boundary.TaxOperationInput;

public interface CalculateTaxUseCase {
    CalculationResult calculate(TaxOperationInput input) throws DomainException;
}
