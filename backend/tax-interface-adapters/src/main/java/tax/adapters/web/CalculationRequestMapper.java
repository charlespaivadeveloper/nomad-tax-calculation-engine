package tax.adapters.web;

import org.springframework.stereotype.Component;
import tax.domain.model.*;
import tax.usecases.boundary.TaxOperationInput;

import java.math.BigDecimal;
import java.util.UUID;

@Component
final class CalculationRequestMapper {

    TaxOperationInput toInput(CalculationRequest request, UUID tenantId, String idempotencyKey) {
        try {
            return TaxOperationInput.builder()
                    .tenantId(tenantId)
                    .operationId(OperationId.builder().value(request.operationId()).build())
                    .idempotencyKey(idempotencyKey)
                    .operationDate(request.operationDate())
                    .currency(Currency.valueOf(request.currency()))
                    .classificationCode(ClassificationCode.builder()
                            .value(request.classificationCode()).build())
                    .taxableBase(new BigDecimal(request.taxableBase()))
                    .simulationContext(SimulationContext.valueOf(request.simulationContext()))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCode.VALIDATION_ERROR, e.getMessage());
        }
    }
}
