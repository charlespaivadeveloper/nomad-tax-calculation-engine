package tax.usecases.interactor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tax.domain.calculation.TaxCalculationService;
import tax.domain.model.Currency;
import tax.domain.model.*;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.boundary.TaxOperationInput;
import tax.usecases.gateway.CalculationResultGateway;
import tax.usecases.gateway.RuleGatewayUnavailableException;
import tax.usecases.gateway.RuleResolutionRequest;
import tax.usecases.gateway.TaxRuleGateway;
import tax.usecases.service.RuleResolutionService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for CalculateTaxInteractor — SPEC-TAX-004 / SPEC-TAX-002 / SPEC-TAX-003.
 * Hand-rolled gateway stubs; no framework wiring. All fixtures SYNTHETIC.
 */
class CalculateTaxInteractorTest {

    static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    static final UUID CBS_RULE_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    static final UUID IBS_RULE_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    static final String HASH_64 = "a".repeat(64);
    static final LocalDate OP_DATE = LocalDate.of(2026, 1, 15);
    static final String ENGINE_VER = "1.0.0";

    CapturingResultGateway resultGateway;
    TaxCalculationService calculator = new TaxCalculationService();

    @BeforeEach
    void setUp() {
        resultGateway = new CapturingResultGateway();
    }

    private CalculateTaxInteractor interactorWith(TaxRuleGateway ruleGateway) {
        var resolution = new RuleResolutionService(ruleGateway,
                EnumSet.of(TaxType.CBS, TaxType.IBS));
        return new CalculateTaxInteractor(resolution, calculator, resultGateway, ENGINE_VER);
    }

    private TaxOperationInput sampleInput() {
        return TaxOperationInput.builder()
                .tenantId(TENANT_ID)
                .operationId(OperationId.builder().value("OP-001").build())
                .idempotencyKey("key-001")
                .operationDate(OP_DATE)
                .currency(Currency.BRL)
                .classificationCode(ClassificationCode.builder().value("GOODS_GENERAL").build())
                .taxableBase(new BigDecimal("1000.00"))
                .simulationContext(SimulationContext.SYNTHETIC)
                .build();
    }

    // ── happy path ────────────────────────────────────────────────────────────

    @Test
    void happyPath_returnCalculationResultWithCorrectFields() {
        var interactor = interactorWith(new TwoRuleGateway());
        var result = interactor.calculate(sampleInput());

        assertNotNull(result.calculationId());
        assertEquals(CalculationStatus.CALCULATED, result.status());
        assertEquals(Currency.BRL, result.currency());
        assertEquals(SimulationContext.SYNTHETIC, result.simulationContext());
        assertEquals(ENGINE_VER, result.engineVersion());
        assertEquals(2, result.components().size());
        assertEquals(TaxType.CBS, result.components().get(0).taxType());
        assertEquals(TaxType.IBS, result.components().get(1).taxType());
        assertEquals(new BigDecimal("88.00"), result.components().get(0).amount().amount());
        assertEquals(new BigDecimal("177.00"), result.components().get(1).amount().amount());
        assertEquals(new BigDecimal("265.00"), result.totalTax().amount());
        assertTrue(result.inputCanonicalHash().matches("[0-9a-f]{64}"),
                "inputCanonicalHash must be 64 lowercase hex chars");
    }

    @Test
    void happyPath_resultIsSavedInGateway() {
        var interactor = interactorWith(new TwoRuleGateway());
        var result = interactor.calculate(sampleInput());

        assertTrue(resultGateway.stored.containsKey(result.calculationId()),
                "result must be persisted in gateway");
        assertEquals(TENANT_ID, resultGateway.tenants.get(result.calculationId()));
    }

    @Test
    void happyPath_componentsCbsBeforeIbs() {
        var interactor = interactorWith(new TwoRuleGateway());
        var result = interactor.calculate(sampleInput());

        assertEquals(TaxType.CBS, result.components().get(0).taxType());
        assertEquals(TaxType.IBS, result.components().get(1).taxType());
    }

    // ── failure modes ─────────────────────────────────────────────────────────

    @Test
    void ruleNotFound_throwsDomainException() {
        var interactor = interactorWith(new EmptyGateway());
        var ex = assertThrows(DomainException.class, () -> interactor.calculate(sampleInput()));
        assertEquals(ErrorCode.RULE_NOT_FOUND, ex.code());
    }

    @Test
    void ruleAmbiguous_throwsDomainException() {
        var interactor = interactorWith(new AmbiguousGateway());
        var ex = assertThrows(DomainException.class, () -> interactor.calculate(sampleInput()));
        assertEquals(ErrorCode.RULE_AMBIGUOUS, ex.code());
    }

    @Test
    void gatewayUnavailable_throwsDomainException() {
        var interactor = interactorWith(new UnavailableGateway());
        var ex = assertThrows(DomainException.class, () -> interactor.calculate(sampleInput()));
        assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE, ex.code());
    }

    @Test
    void nullInput_throwsNullPointerException() {
        var interactor = interactorWith(new TwoRuleGateway());
        assertThrows(NullPointerException.class, () -> interactor.calculate(null));
    }

    // ── stubs ─────────────────────────────────────────────────────────────────

    private static TaxRuleSnapshot cbsSnapshot() {
        return TaxRuleSnapshot.builder()
                .id(CBS_RULE_ID).taxType(TaxType.CBS)
                .classificationCode(ClassificationCode.builder().value("GOODS_GENERAL").build())
                .period(TaxPeriod.builder().validFrom(LocalDate.of(2026, 1, 1)).validTo(null).build())
                .rateDecimal(TaxRate.of("0.088000000"))
                .snapshotHash(HASH_64).status(RuleStatus.PUBLISHED).engineVersion(ENGINE_VER)
                .build();
    }

    private static TaxRuleSnapshot ibsSnapshot() {
        return TaxRuleSnapshot.builder()
                .id(IBS_RULE_ID).taxType(TaxType.IBS)
                .classificationCode(ClassificationCode.builder().value("GOODS_GENERAL").build())
                .period(TaxPeriod.builder().validFrom(LocalDate.of(2026, 1, 1)).validTo(null).build())
                .rateDecimal(TaxRate.of("0.177000000"))
                .snapshotHash(HASH_64).status(RuleStatus.PUBLISHED).engineVersion(ENGINE_VER)
                .build();
    }

    private static class TwoRuleGateway implements TaxRuleGateway {
        @Override
        public List<TaxRuleSnapshot> findPublished(RuleResolutionRequest r)
                throws RuleGatewayUnavailableException {
            return List.of(cbsSnapshot(), ibsSnapshot());
        }
    }

    private static class EmptyGateway implements TaxRuleGateway {
        @Override
        public List<TaxRuleSnapshot> findPublished(RuleResolutionRequest r)
                throws RuleGatewayUnavailableException {
            return List.of();
        }
    }

    private static class AmbiguousGateway implements TaxRuleGateway {
        @Override
        public List<TaxRuleSnapshot> findPublished(RuleResolutionRequest r)
                throws RuleGatewayUnavailableException {
            return List.of(cbsSnapshot(), cbsSnapshot());
        }
    }

    private static class UnavailableGateway implements TaxRuleGateway {
        @Override
        public List<TaxRuleSnapshot> findPublished(RuleResolutionRequest r)
                throws RuleGatewayUnavailableException {
            throw new RuleGatewayUnavailableException();
        }
    }

    static class CapturingResultGateway implements CalculationResultGateway {
        final Map<UUID, CalculationResult> stored = new HashMap<>();
        final Map<UUID, UUID> tenants = new HashMap<>();

        @Override
        public void save(CalculationResult result, UUID tenantId) {
            stored.put(result.calculationId(), result);
            tenants.put(result.calculationId(), tenantId);
        }

        @Override
        public Optional<CalculationResult> findById(UUID calculationId, UUID tenantId) {
            var r = stored.get(calculationId);
            if (r == null) return Optional.empty();
            if (!tenants.get(calculationId).equals(tenantId)) return Optional.empty();
            return Optional.of(r);
        }
    }
}
