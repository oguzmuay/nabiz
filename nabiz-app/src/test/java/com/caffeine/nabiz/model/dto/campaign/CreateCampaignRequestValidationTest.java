package com.caffeine.nabiz.model.dto.campaign;

import com.caffeine.nabiz.model.CampaignType;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

// C1: zaman-penceresi guard'i serviste degil, request DTO'sunun @AssertTrue
// kisitinda (isTimeWindowValid). Bu test kurali YENI EVINDE kanitlar: gercek bir
// Validator ile calisir, boylece @Valid controller sinirinda ayni ihlali uretecegi
// dogrulanir. Servise hic gidilmedigi icin "yazmadan once reddet" garantisi
// yapisal olarak korunur (repository'lere dokunulmaz).
class CreateCampaignRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void rejectsWhenEndIsNotAfterStart() {
        Instant sameTime = Instant.parse("2026-07-18T12:00:00Z");
        CreateCampaignRequest request = new CreateCampaignRequest(
                42L,
                "Kampanya",
                "Açıklama",
                CampaignType.FIXED_PRICE,
                new BigDecimal("100"),
                sameTime,
                sameTime,
                0);

        var violations = validator.validate(request);

        assertThat(violations)
                .extracting(v -> v.getMessage())
                .contains("Bitiş zamanı başlangıç zamanından sonra olmalıdır");
    }

    @Test
    void acceptsWhenEndIsAfterStart() {
        Instant startsAt = Instant.parse("2026-07-18T12:00:00Z");
        CreateCampaignRequest request = new CreateCampaignRequest(
                42L,
                "Kampanya",
                "Açıklama",
                CampaignType.FIXED_PRICE,
                new BigDecimal("100"),
                startsAt,
                startsAt.plus(2, ChronoUnit.DAYS),
                0);

        Set<?> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }
}
