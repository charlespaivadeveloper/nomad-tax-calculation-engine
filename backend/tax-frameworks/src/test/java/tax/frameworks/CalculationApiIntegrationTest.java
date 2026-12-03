package tax.frameworks;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tax.domain.model.RuleStatus;
import tax.domain.model.TaxType;
import tax.frameworks.persistence.TaxRuleEntity;
import tax.frameworks.persistence.TaxRuleJpaRepository;

import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * Full HTTP integration tests — SPEC-TAX-004 IT-RC-001..IT-RC-007.
 * Uses real PostgreSQL (Testcontainers) for rule resolution.
 * Uses in-memory CalculationResultGateway for calculation persistence.
 * All fixtures SYNTHETIC.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CalculationApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("nomad_tax_it")
                    .withUsername("nomad")
                    .withPassword("nomad_secret");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",      POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.flyway.enabled",      () -> "false");
        r.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .load().migrate();
    }

    @Autowired TestRestTemplate rest;
    @Autowired TaxRuleJpaRepository ruleRepo;
    @MockBean  JwtDecoder jwtDecoder;

    static final UUID TENANT_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    static final UUID TENANT_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    static String lastCalculationId;

    @BeforeEach
    void setUp() {
        stubDecoder(TENANT_A);
        ruleRepo.deleteAll();
        ruleRepo.save(ruleEntity(TENANT_A, TaxType.CBS, "0.088000000"));
        ruleRepo.save(ruleEntity(TENANT_A, TaxType.IBS, "0.177000000"));
    }

    // IT-RC-001 / S-RC-001: POST success → 201
    @Test
    @Order(1)
    void itRc001_postCalculation_returns201() {
        var resp = post(TENANT_A, "idem-" + UUID.randomUUID(), requestBody());

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getHeaders().getFirst("Location")).startsWith("/v1/tax-calculations/");
        assertThat(resp.getBody()).isNotNull();

        var body = resp.getBody();
        assertThat(body).contains("\"status\":\"CALCULATED\"");
        assertThat(body).contains("\"currency\":\"BRL\"");
        assertThat(body).contains("\"simulationContext\":\"SYNTHETIC\"");
        assertThat(body).contains("\"totalTax\":\"265.00\"");

        lastCalculationId = extractField(body, "calculationId");
    }

    // IT-RC-001: GET by ID → 200 round-trip
    @Test
    @Order(2)
    void itRc001_getCalculation_returns200() {
        assumeCalculationCreated();

        var resp = get(TENANT_A, lastCalculationId);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).contains("\"calculationId\":\"" + lastCalculationId + "\"");
        assertThat(resp.getBody()).contains("\"totalTax\":\"265.00\"");
    }

    // IT-RC-003: 2xx → application/json; 4xx → application/problem+json
    @Test
    @Order(3)
    void itRc003_contentTypeHeaders() {
        var okResp = post(TENANT_A, "idem-" + UUID.randomUUID(), requestBody());
        assertThat(okResp.getHeaders().getContentType()).isNotNull();
        assertThat(okResp.getHeaders().getContentType().toString())
                .startsWith("application/json");

        var errResp = post(TENANT_A, null, requestBody());
        assertThat(errResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(errResp.getHeaders().getContentType().toString())
                .contains("application/problem+json");
    }

    // IT-RC-004: monetary values are JSON strings
    @Test
    @Order(4)
    void itRc004_monetaryValuesAreStrings() {
        var resp = post(TENANT_A, "idem-" + UUID.randomUUID(), requestBody());
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var body = resp.getBody();
        // values must be quoted strings, not bare numbers
        assertThat(body).contains("\"totalTax\":\"265.00\"");
        assertThat(body).contains("\"amount\":\"88.00\"");
        assertThat(body).contains("\"taxableBase\":\"1000.0000\"");
        assertThat(body).contains("\"rate\":\"0.088000000\"");
    }

    // IT-RC-005: cross-tenant isolation → 404
    @Test
    @Order(5)
    void itRc005_crossTenantIsolation_returns404() {
        assumeCalculationCreated();

        // tenant B tries to access tenant A's calculation
        stubDecoder(TENANT_B);
        ruleRepo.save(ruleEntity(TENANT_B, TaxType.CBS, "0.088000000"));
        ruleRepo.save(ruleEntity(TENANT_B, TaxType.IBS, "0.177000000"));

        var resp = get(TENANT_B, lastCalculationId);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(resp.getBody()).contains("\"code\":\"CALCULATION_NOT_FOUND\"");
    }

    // IT-RC-006: missing Idempotency-Key → 400 not 500
    @Test
    @Order(6)
    void itRc006_missingIdempotencyKey_returns400() {
        var resp = post(TENANT_A, null, requestBody());
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody()).contains("\"code\":\"VALIDATION_ERROR\"");
    }

    // IT-RC-007: X-Correlation-ID echoed
    @Test
    @Order(7)
    void itRc007_correlationIdEchoed() {
        var corrId = UUID.randomUUID().toString();
        var headers = authHeaders(TENANT_A, "idem-" + UUID.randomUUID());
        headers.set("X-Correlation-ID", corrId);
        var entity = new HttpEntity<>(requestBody(), headers);

        var resp = rest.exchange("/v1/tax-calculations", HttpMethod.POST, entity, String.class);

        assertThat(resp.getHeaders().getFirst("X-Correlation-ID")).isEqualTo(corrId);
        assertThat(resp.getBody()).doesNotContain(TENANT_A.toString());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private ResponseEntity<String> post(UUID tenant, String idempotencyKey, String body) {
        stubDecoder(tenant);
        var headers = authHeaders(tenant, idempotencyKey);
        var entity = new HttpEntity<>(body, headers);
        return rest.exchange("/v1/tax-calculations", HttpMethod.POST, entity, String.class);
    }

    private ResponseEntity<String> get(UUID tenant, String calculationId) {
        stubDecoder(tenant);
        var headers = authHeaders(tenant, null);
        var entity = new HttpEntity<>(null, headers);
        return rest.exchange("/v1/tax-calculations/" + calculationId,
                HttpMethod.GET, entity, String.class);
    }

    private HttpHeaders authHeaders(UUID tenant, String idempotencyKey) {
        stubDecoder(tenant);
        var h = new HttpHeaders();
        h.setBearerAuth("test-token");
        h.setContentType(MediaType.APPLICATION_JSON);
        if (idempotencyKey != null) h.set("Idempotency-Key", idempotencyKey);
        return h;
    }

    private void stubDecoder(UUID tenantId) {
        var jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("tenant_id", tenantId.toString())
                .claim("sub", "test-user")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        Mockito.when(jwtDecoder.decode(anyString())).thenReturn(jwt);
    }

    private static String requestBody() {
        return """
                {"operationId":"OP-001","operationDate":"2026-01-15",
                 "currency":"BRL","classificationCode":"GOODS_GENERAL",
                 "taxableBase":"1000.00","simulationContext":"SYNTHETIC"}""";
    }

    private static TaxRuleEntity ruleEntity(UUID tenantId, TaxType type, String rate) {
        return TaxRuleEntity.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .taxType(type)
                .classificationCode("GOODS_GENERAL")
                .validFrom(java.time.LocalDate.of(2026, 1, 1))
                .validTo(null)
                .rateDecimal(new BigDecimal(rate))
                .snapshotHash("a".repeat(64))
                .status(RuleStatus.PUBLISHED)
                .engineVersion("1.0.0")
                .createdAt(OffsetDateTime.now())
                .build();
    }

    private static String extractField(String json, String field) {
        int idx = json.indexOf("\"" + field + "\":\"");
        if (idx < 0) return null;
        int start = idx + field.length() + 4;
        int end = json.indexOf("\"", start);
        return json.substring(start, end);
    }

    private static void assumeCalculationCreated() {
        Assumptions.assumeTrue(lastCalculationId != null,
                "Skipping: calculation must be created by Order(1) test first");
    }
}
