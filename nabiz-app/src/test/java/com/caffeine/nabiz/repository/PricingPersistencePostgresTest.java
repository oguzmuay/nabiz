package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.RuleCondition;
import com.caffeine.nabiz.model.RuleDefinition;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.RuleSetVersion;
import com.caffeine.nabiz.model.Segment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataAccessException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class PricingPersistencePostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private RuleSetVersionRepository ruleSetRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate sql;

    @BeforeEach
    void setUp() {
        sql = new JdbcTemplate(dataSource);
        sql.execute("TRUNCATE TABLE pricing_rule_set CASCADE");
    }

    @Test
    void persistsTypedConditionsAndSingleEffectAsOneDraftVersion() {
        RuleSetVersion draft = RuleSetVersion.draft();
        RuleDefinition definition = new RuleDefinition(
                "Premium kahve",
                RulePhase.LINE,
                0,
                RuleEffectType.PERCENTAGE_DISCOUNT,
                new BigDecimal("12.5"));
        definition.addCondition(RuleCondition.segment(Segment.PREMIUM));
        definition.addCondition(RuleCondition.category(ProductCategory.COFFEE));
        draft.addDefinition(definition);

        Long id = ruleSetRepository.saveAndFlush(draft).getId();
        entityManager.clear();

        RuleSetVersion stored = ruleSetRepository.findById(id).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(RuleSetStatus.DRAFT);
        assertThat(stored.getCreatedAt()).isNotNull();
        assertThat(stored.getDefinitions()).singleElement().satisfies(rule -> {
            assertThat(rule.getEffectType()).isEqualTo(RuleEffectType.PERCENTAGE_DISCOUNT);
            assertThat(rule.getEffectValue()).isEqualByComparingTo("12.5");
            assertThat(rule.getConditions())
                    .extracting(RuleCondition::getDimension)
                    .containsExactlyInAnyOrder(
                            com.caffeine.nabiz.pricing.ConditionDimension.SEGMENT,
                            com.caffeine.nabiz.pricing.ConditionDimension.CATEGORY);
        });
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void databaseAllowsOnlyOneActiveVersionAndKeepsHistoricalVersions() {
        long first = insertDraft();
        activate(first);
        long second = insertDraft();

        assertThatThrownBy(() -> activate(second)).isInstanceOf(DataAccessException.class);

        sql.update("UPDATE pricing_rule_set SET status = 'HISTORICAL' WHERE id = ?", first);
        activate(second);

        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'ACTIVE'",
                Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE status = 'HISTORICAL'",
                Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject(
                "SELECT published_at IS NOT NULL FROM pricing_rule_set WHERE id = ?",
                Boolean.class, first)).isTrue();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void databaseRejectsChangesToPublishedDefinitionsAndSets() {
        long ruleSetId = insertDraft();
        long definitionId = insertDefinition(ruleSetId);
        sql.update("""
                INSERT INTO pricing_rule_condition (rule_definition_id, dimension, segment)
                VALUES (?, 'SEGMENT', 'PREMIUM')
                """, definitionId);
        activate(ruleSetId);

        assertThatThrownBy(() -> sql.update(
                "UPDATE pricing_rule_definition SET name = 'Değişti' WHERE id = ?",
                definitionId)).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> sql.update(
                "DELETE FROM pricing_rule_set WHERE id = ?",
                ruleSetId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void databaseRejectsAConditionWhoseValueDoesNotMatchItsDimension() {
        long definitionId = insertDefinition(insertDraft());

        assertThatThrownBy(() -> sql.update("""
                INSERT INTO pricing_rule_condition (rule_definition_id, dimension, segment)
                VALUES (?, 'CATEGORY', 'PREMIUM')
                """, definitionId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void draftCanBeDeletedTogetherWithItsDefinitionsAndConditions() {
        long ruleSetId = insertDraft();
        long definitionId = insertDefinition(ruleSetId);
        sql.update("""
                INSERT INTO pricing_rule_condition (rule_definition_id, dimension, segment)
                VALUES (?, 'SEGMENT', 'PREMIUM')
                """, definitionId);

        sql.update("DELETE FROM pricing_rule_set WHERE id = ?", ruleSetId);

        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_set WHERE id = ?",
                Integer.class, ruleSetId)).isZero();
        assertThat(sql.queryForObject(
                "SELECT count(*) FROM pricing_rule_definition WHERE id = ?",
                Integer.class, definitionId)).isZero();
    }

    private long insertDraft() {
        return sql.queryForObject("""
                INSERT INTO pricing_rule_set (status) VALUES ('DRAFT') RETURNING id
                """, Long.class);
    }

    private long insertDefinition(long ruleSetId) {
        return sql.queryForObject("""
                INSERT INTO pricing_rule_definition
                    (rule_set_id, name, phase, sort_order, effect_type, effect_value)
                VALUES (?, 'Test kuralı', 'BASKET', 0, 'FIXED_DISCOUNT', 10)
                RETURNING id
                """, Long.class, ruleSetId);
    }

    private void activate(long ruleSetId) {
        sql.update("UPDATE pricing_rule_set SET status = 'ACTIVE' WHERE id = ?", ruleSetId);
    }
}
