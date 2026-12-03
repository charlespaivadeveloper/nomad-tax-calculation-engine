package tax.frameworks.persistence;

import tax.usecases.boundary.CalculationResult;
import tax.usecases.gateway.CalculationResultGateway;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// TAX-008 will replace this with a JPA adapter persisting to PostgreSQL
public final class InMemoryCalculationResultGateway implements CalculationResultGateway {

    private final ConcurrentHashMap<UUID, CalculationResult> results = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> tenants = new ConcurrentHashMap<>();

    @Override
    public void save(CalculationResult result, UUID tenantId) {
        results.put(result.calculationId(), result);
        tenants.put(result.calculationId(), tenantId);
    }

    @Override
    public Optional<CalculationResult> findById(UUID calculationId, UUID tenantId) {
        return Optional.ofNullable(results.get(calculationId))
                .filter(r -> tenantId.equals(tenants.get(calculationId)));
    }
}
