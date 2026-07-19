package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.PricingAdminConflictException;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.config.PricingConfiguration;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingLine;
import com.caffeine.nabiz.pricing.PricingResult;
import com.caffeine.nabiz.service.PricingService;
import com.caffeine.nabiz.model.dto.PricingAdminModels;
import com.caffeine.nabiz.model.dto.PricingAdminModels.ConditionInput;
import com.caffeine.nabiz.model.dto.PricingAdminModels.ReorderInput;
import com.caffeine.nabiz.model.dto.PricingAdminModels.RuleInput;
import com.caffeine.nabiz.model.dto.PricingAdminModels.RuleSetView;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.RuleSetStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PricingAdminService.class, PricingService.class, PricingConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PricingAdminLifecyclePostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private PricingAdminService service;

    @Autowired
    private PricingService pricingService;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate sql;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE pricing_rule_set CASCADE");
    }

    @Test
    void copiesActiveVersionReordersWithinPhasesAndPublishesAtomically() {
        RuleSetView firstDraft = service.createDraft();
        firstDraft = service.addRule(firstDraft.id(), segmentRule("Premium", "10"));
        RuleSetView firstActive = service.publish(firstDraft.id());

        RuleSetView secondDraft = service.createDraft();
        assertThat(secondDraft.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isNotEqualTo(firstActive.rules().getFirst().id());
            assertThat(rule.phase()).isEqualTo(RulePhase.BASKET);
        });

        secondDraft = service.addRule(secondDraft.id(), categoryRule("Kahve", ProductCategory.COFFEE));
        secondDraft = service.addRule(secondDraft.id(), categoryRule("Elektronik", ProductCategory.ELECTRONICS));
        List<Long> reversed = secondDraft.rules().stream()
                .filter(rule -> rule.phase() == RulePhase.LINE)
                .map(PricingAdminModels.RuleView::id)
                .sorted(java.util.Comparator.reverseOrder())
                .toList();
        secondDraft = service.reorder(secondDraft.id(), RulePhase.LINE, new ReorderInput(reversed));

        RuleSetView secondActive = service.publish(secondDraft.id());

        assertThat(secondActive.status()).isEqualTo(RuleSetStatus.ACTIVE);
        assertThat(secondActive.rules().stream().filter(rule -> rule.phase() == RulePhase.LINE)
                .map(PricingAdminModels.RuleView::id)).containsExactlyElementsOf(reversed);
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'ACTIVE'", Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'HISTORICAL'", Integer.class)).isEqualTo(1);
    }

    @Test
    void concurrentPublishLeavesExactlyOneActiveVersion() throws Exception {
        RuleSetView initial = service.createDraft();
        initial = service.addRule(initial.id(), segmentRule("İlk sürüm", "5"));
        service.publish(initial.id());

        RuleSetView draft = service.createDraft();
        long draftId = draft.id();
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> publishAfter(start, draftId));
            Future<Boolean> second = executor.submit(() -> publishAfter(start, draftId));
            start.countDown();

            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }

        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'ACTIVE'", Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'DRAFT'", Integer.class)).isZero();
    }

    @Test
    void publishedAdminOrderDrivesTheTwoPhaseRuntimeEngine() {
        RuleSetView draft = service.createDraft();
        draft = service.addRule(draft.id(), categoryDiscount("Önce 200 TL", "200"));
        draft = service.addRule(draft.id(), categoryPercentage("Sonra yüzde 10", "10"));
        draft = service.addRule(draft.id(), segmentFixedDiscount("Sepette 100 TL", "100"));
        service.publish(draft.id());

        PricingResult result = pricingService.calculate(new PricingContext(
                java.util.Set.of(Segment.PREMIUM.name()),
                List.of(new PricingLine(
                        1, 10, ProductCategory.ELECTRONICS.name(), 100, 1, new BigDecimal("1000")))));

        assertThat(result.finalTotal()).isEqualByComparingTo("620");
        assertThat(result.adjustments())
                .extracting(adjustment -> adjustment.ruleName())
                .containsExactly("Önce 200 TL", "Sonra yüzde 10", "Sepette 100 TL");
    }

    private boolean publishAfter(CountDownLatch start, long draftId) throws InterruptedException {
        start.await();
        try {
            service.publish(draftId);
            return true;
        } catch (PricingAdminConflictException exception) {
            return false;
        }
    }

    private RuleInput segmentRule(String name, String value) {
        return new RuleInput(name, RuleEffectType.PERCENTAGE_DISCOUNT, new BigDecimal(value),
                List.of(new ConditionInput(
                        ConditionDimension.SEGMENT, Segment.PREMIUM, null, null, null)));
    }

    private RuleInput categoryRule(String name, ProductCategory category) {
        return new RuleInput(name, RuleEffectType.FIXED_DISCOUNT, new BigDecimal("10"),
                List.of(new ConditionInput(
                        ConditionDimension.CATEGORY, null, category, null, null)));
    }

    private RuleInput categoryDiscount(String name, String value) {
        return new RuleInput(name, RuleEffectType.FIXED_DISCOUNT, new BigDecimal(value),
                List.of(new ConditionInput(
                        ConditionDimension.CATEGORY, null, ProductCategory.ELECTRONICS, null, null)));
    }

    private RuleInput categoryPercentage(String name, String value) {
        return new RuleInput(name, RuleEffectType.PERCENTAGE_DISCOUNT, new BigDecimal(value),
                List.of(new ConditionInput(
                        ConditionDimension.CATEGORY, null, ProductCategory.ELECTRONICS, null, null)));
    }

    private RuleInput segmentFixedDiscount(String name, String value) {
        return new RuleInput(name, RuleEffectType.FIXED_DISCOUNT, new BigDecimal(value),
                List.of(new ConditionInput(
                        ConditionDimension.SEGMENT, Segment.PREMIUM, null, null, null)));
    }
}
