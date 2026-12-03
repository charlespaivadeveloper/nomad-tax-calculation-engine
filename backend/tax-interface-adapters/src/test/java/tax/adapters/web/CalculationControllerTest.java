package tax.adapters.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import tax.domain.model.*;
import tax.usecases.boundary.CalculationResult;
import tax.usecases.gateway.RuleGatewayUnavailableException;
import tax.usecases.port.CalculateTaxUseCase;
import tax.usecases.port.GetCalculationUseCase;
import tax.usecases.port.ReplayCalculationUseCase;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CalculationController.class)
@Import({CalculationRequestMapper.class, CalculationResponseMapper.class})
class CalculationControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockBean JwtDecoder jwtDecoder;
    @MockBean CalculateTaxUseCase calculateTaxUseCase;
    @MockBean GetCalculationUseCase getCalculationUseCase;
    @MockBean ReplayCalculationUseCase replayCalculationUseCase;

    static final UUID TENANT_ID  = UUID.fromString("11111111-1111-1111-1111-111111111111");
    static final UUID CALC_ID    = UUID.fromString("22222222-2222-2222-2222-222222222222");
    static final UUID RULE_ID    = UUID.fromString("33333333-3333-3333-3333-333333333333");
    static final String CORR_ID  = "44444444-4444-4444-4444-444444444444";
    static final String IDEM_KEY = "idem-001";

    // S-RC-004: Idempotency-Key absent → 400 VALIDATION_ERROR
    @Test
    void sRc004_missingIdempotencyKey_returns400() throws Exception {
        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    // S-RC-005: required body field absent → 400
    @Test
    void sRc005_missingTaxableBase_returns400() throws Exception {
        String body = """
                {"operationId":"OP-001","operationDate":"2026-01-15",
                 "currency":"BRL","classificationCode":"GOODS_GENERAL",
                 "simulationContext":"SYNTHETIC"}""";

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // S-RC-006: classificationCode pattern violation → 400
    @Test
    void sRc006_invalidClassificationCode_returns400() throws Exception {
        String body = """
                {"operationId":"OP-001","operationDate":"2026-01-15",
                 "currency":"BRL","classificationCode":"goods-general",
                 "taxableBase":"1000.00","simulationContext":"SYNTHETIC"}""";

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // S-RC-007: use case throws RULE_NOT_FOUND → 422
    @Test
    void sRc007_ruleNotFound_returns422() throws Exception {
        when(calculateTaxUseCase.calculate(any()))
                .thenThrow(new DomainException(ErrorCode.RULE_NOT_FOUND,
                        "no published rule for GOODS_GENERAL [CBS] on 2026-01-15"));

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.code").value("RULE_NOT_FOUND"));
    }

    // S-RC-008: use case throws RULE_AMBIGUOUS → 409
    @Test
    void sRc008_ruleAmbiguous_returns409() throws Exception {
        when(calculateTaxUseCase.calculate(any()))
                .thenThrow(new DomainException(ErrorCode.RULE_AMBIGUOUS,
                        "multiple PUBLISHED rules for GOODS_GENERAL [CBS] on 2026-02-01"));

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RULE_AMBIGUOUS"));
    }

    // S-RC-009: use case throws DEPENDENCY_UNAVAILABLE → 503
    @Test
    void sRc009_dependencyUnavailable_returns503() throws Exception {
        when(calculateTaxUseCase.calculate(any()))
                .thenThrow(new DomainException(ErrorCode.DEPENDENCY_UNAVAILABLE, "rule store unavailable"));

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"));
    }

    // S-RC-010: GET by ID → 200 with correct body
    @Test
    void sRc010_getById_returns200() throws Exception {
        when(getCalculationUseCase.getById(CALC_ID, TENANT_ID)).thenReturn(sampleResult());

        mockMvc.perform(get("/v1/tax-calculations/{id}", CALC_ID)
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString()))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.calculationId").value(CALC_ID.toString()))
                .andExpect(jsonPath("$.totalTax").value("265.00"))
                .andExpect(jsonPath("$.components[0].taxType").value("CBS"))
                .andExpect(jsonPath("$.components[1].taxType").value("IBS"));
    }

    // S-RC-011: GET not found → 404
    @Test
    void sRc011_getByIdNotFound_returns404() throws Exception {
        when(getCalculationUseCase.getById(any(), any()))
                .thenThrow(new DomainException(ErrorCode.CALCULATION_NOT_FOUND,
                        "calculation not found"));

        mockMvc.perform(get("/v1/tax-calculations/{id}", UUID.randomUUID())
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CALCULATION_NOT_FOUND"));
    }

    // S-RC-015: no Bearer token → 401
    @Test
    void sRc015_missingBearerToken_returns401() throws Exception {
        mockMvc.perform(get("/v1/tax-calculations/{id}", CALC_ID))
                .andExpect(status().isUnauthorized());
    }

    // S-RC-001: successful POST → 201 with correct body shape
    @Test
    void sRc001_successfulPost_returns201WithCorrectBody() throws Exception {
        when(calculateTaxUseCase.calculate(any())).thenReturn(sampleResult());

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .header("X-Correlation-ID", CORR_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Location",
                        "/v1/tax-calculations/" + CALC_ID))
                .andExpect(jsonPath("$.calculationId").value(CALC_ID.toString()))
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.simulationContext").value("SYNTHETIC"))
                .andExpect(jsonPath("$.totalTax").value("265.00"))
                .andExpect(jsonPath("$.components[0].taxType").value("CBS"))
                .andExpect(jsonPath("$.components[0].taxableBase").value("1000.0000"))
                .andExpect(jsonPath("$.components[0].amount").value("88.00"))
                .andExpect(jsonPath("$.components[1].taxType").value("IBS"))
                .andExpect(jsonPath("$.components[1].amount").value("177.00"));
    }

    // IT-RC-003: 2xx → application/json; 4xx → application/problem+json
    @Test
    void itRc003_errorResponseHasProblemJsonContentType() throws Exception {
        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"));
    }

    // IT-RC-006: missing Idempotency-Key returns 400 (not 500/NPE)
    @Test
    void itRc006_missingIdempotencyKeyNoNpe() throws Exception {
        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    // IT-RC-007: X-Correlation-ID echoed in response
    @Test
    void itRc007_correlationIdEchoedInResponse() throws Exception {
        when(calculateTaxUseCase.calculate(any())).thenReturn(sampleResult());

        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("Idempotency-Key", IDEM_KEY)
                .header("X-Correlation-ID", CORR_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-ID", CORR_ID));
    }

    // IT-RC-007 (error path): correlation ID present in error response too
    @Test
    void itRc007_correlationIdInErrorResponse() throws Exception {
        mockMvc.perform(post("/v1/tax-calculations")
                .with(jwt().jwt(j -> j.claim("tenant_id", TENANT_ID.toString())))
                .header("X-Correlation-ID", CORR_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validRequestBody()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Correlation-ID", CORR_ID))
                .andExpect(jsonPath("$.correlationId").value(CORR_ID));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static String validRequestBody() {
        return """
                {"operationId":"OP-001","operationDate":"2026-01-15",
                 "currency":"BRL","classificationCode":"GOODS_GENERAL",
                 "taxableBase":"1000.00","simulationContext":"SYNTHETIC"}""";
    }

    private static CalculationResult sampleResult() {
        var cbs = TaxComponent.builder()
                .taxType(TaxType.CBS)
                .taxableBase(new BigDecimal("1000.0000"))
                .rate(new BigDecimal("0.088000000"))
                .amount(Money.of("88.00", Currency.BRL))
                .build();
        var ibs = TaxComponent.builder()
                .taxType(TaxType.IBS)
                .taxableBase(new BigDecimal("1000.0000"))
                .rate(new BigDecimal("0.177000000"))
                .amount(Money.of("177.00", Currency.BRL))
                .build();
        return CalculationResult.builder()
                .calculationId(CALC_ID)
                .status(CalculationStatus.CALCULATED)
                .currency(Currency.BRL)
                .components(List.of(cbs, ibs))
                .totalTax(Money.of("265.00", Currency.BRL))
                .ruleVersionId(RULE_ID)
                .engineVersion("1.0.0")
                .simulationContext(SimulationContext.SYNTHETIC)
                .inputCanonicalHash("a".repeat(64))
                .build();
    }
}
