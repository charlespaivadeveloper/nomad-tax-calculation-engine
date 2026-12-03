package tax.frameworks.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tax.domain.calculation.TaxCalculationService;
import tax.domain.model.TaxType;
import tax.frameworks.persistence.InMemoryCalculationResultGateway;
import tax.usecases.gateway.CalculationResultGateway;
import tax.usecases.gateway.TaxRuleGateway;
import tax.usecases.interactor.CalculateTaxInteractor;
import tax.usecases.interactor.GetCalculationInteractor;
import tax.usecases.interactor.ReplayCalculationInteractor;
import tax.usecases.port.CalculateTaxUseCase;
import tax.usecases.port.GetCalculationUseCase;
import tax.usecases.port.ReplayCalculationUseCase;
import tax.usecases.service.RuleResolutionService;

import java.util.EnumSet;

@Configuration
class UseCaseConfig {

    @Bean
    CalculationResultGateway calculationResultGateway() {
        return new InMemoryCalculationResultGateway();
    }

    @Bean
    TaxCalculationService taxCalculationService() {
        return new TaxCalculationService();
    }

    @Bean
    CalculateTaxUseCase calculateTaxUseCase(
            TaxRuleGateway ruleGateway,
            TaxCalculationService calculationService,
            CalculationResultGateway resultGateway,
            @Value("${tax.engine.version}") String engineVersion) {
        var resolution = new RuleResolutionService(ruleGateway, EnumSet.of(TaxType.CBS, TaxType.IBS));
        return new CalculateTaxInteractor(resolution, calculationService, resultGateway, engineVersion);
    }

    @Bean
    GetCalculationUseCase getCalculationUseCase(CalculationResultGateway resultGateway) {
        return new GetCalculationInteractor(resultGateway);
    }

    @Bean
    ReplayCalculationUseCase replayCalculationUseCase() {
        return new ReplayCalculationInteractor();
    }
}
