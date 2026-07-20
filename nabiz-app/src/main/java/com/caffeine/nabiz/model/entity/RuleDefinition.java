package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "pricing_rule_definition")
public class RuleDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "rule_set_id", nullable = false)
    private RuleSetVersion ruleSet;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RulePhase phase;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "effect_type", nullable = false)
    private RuleEffectType effectType;

    @Column(name = "effect_value", nullable = false, precision = 19, scale = 4)
    private BigDecimal effectValue;

    @OneToMany(mappedBy = "ruleDefinition", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RuleCondition> conditions = new ArrayList<>();

    protected RuleDefinition() {
    }

    public RuleDefinition(
            String name,
            RulePhase phase,
            int sortOrder,
            RuleEffectType effectType,
            BigDecimal effectValue
    ) {
        changeName(name);
        moveTo(phase, sortOrder);
        changeEffect(effectType, effectValue);
    }

    public void changeName(String name) {
        requireMutable();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Kural adı boş olamaz");
        }
        this.name = name.strip();
    }

    public void moveTo(RulePhase phase, int sortOrder) {
        requireMutable();
        this.phase = Objects.requireNonNull(phase, "phase");
        if (sortOrder < 0) {
            throw new IllegalArgumentException("Kural sırası negatif olamaz");
        }
        this.sortOrder = sortOrder;
    }

    public void changeEffect(RuleEffectType effectType, BigDecimal effectValue) {
        requireMutable();
        this.effectType = Objects.requireNonNull(effectType, "effectType");
        Objects.requireNonNull(effectValue, "effectValue");
        if (effectValue.signum() < 0
                || (effectType == RuleEffectType.PERCENTAGE_DISCOUNT
                && effectValue.compareTo(new BigDecimal("100")) > 0)) {
            throw new IllegalArgumentException("Etki değeri seçilen etki tipi için geçersiz");
        }
        this.effectValue = effectValue;
    }

    public void addCondition(RuleCondition condition) {
        requireMutable();
        Objects.requireNonNull(condition, "condition");
        condition.attachTo(this);
        conditions.add(condition);
    }

    public void removeCondition(RuleCondition condition) {
        requireMutable();
        if (conditions.remove(condition)) {
            condition.detachFrom(this);
        }
    }

    private void requireMutable() {
        if (ruleSet != null) {
            ruleSet.requireDraft();
        }
    }

    void attachTo(RuleSetVersion targetRuleSet) {
        if (ruleSet != null && ruleSet != targetRuleSet) {
            throw new IllegalStateException("Kural tanımı başka bir kural setine bağlı");
        }
        ruleSet = targetRuleSet;
    }

    void detachFrom(RuleSetVersion sourceRuleSet) {
        if (ruleSet == sourceRuleSet) {
            ruleSet = null;
        }
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public RulePhase getPhase() {
        return phase;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public RuleEffectType getEffectType() {
        return effectType;
    }

    public BigDecimal getEffectValue() {
        return effectValue;
    }

    public List<RuleCondition> getConditions() {
        return Collections.unmodifiableList(conditions);
    }

}
