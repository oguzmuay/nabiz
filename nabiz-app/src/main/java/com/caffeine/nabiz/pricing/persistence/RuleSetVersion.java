package com.caffeine.nabiz.pricing.persistence;

import com.caffeine.nabiz.model.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "pricing_rule_set")
public class RuleSetVersion extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RuleSetStatus status;

    @Column(name = "published_at", insertable = false, updatable = false)
    private Instant publishedAt;

    @OneToMany(mappedBy = "ruleSet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RuleDefinition> definitions = new ArrayList<>();

    protected RuleSetVersion() {
    }

    public static RuleSetVersion draft() {
        RuleSetVersion ruleSet = new RuleSetVersion();
        ruleSet.status = RuleSetStatus.DRAFT;
        return ruleSet;
    }

    public void addDefinition(RuleDefinition definition) {
        requireDraft();
        Objects.requireNonNull(definition, "definition");
        definition.attachTo(this);
        definitions.add(definition);
    }

    public void removeDefinition(RuleDefinition definition) {
        requireDraft();
        if (definitions.remove(definition)) {
            definition.detachFrom(this);
        }
    }

    public void activate() {
        requireDraft();
        status = RuleSetStatus.ACTIVE;
    }

    public void markHistorical() {
        if (status != RuleSetStatus.ACTIVE) {
            throw new IllegalStateException("Yalnız ACTIVE kural seti geçmişe alınabilir");
        }
        status = RuleSetStatus.HISTORICAL;
    }

    void requireDraft() {
        if (status != RuleSetStatus.DRAFT) {
            throw new IllegalStateException("Yalnız DRAFT kural seti değiştirilebilir");
        }
    }

    public Long getId() {
        return id;
    }

    public RuleSetStatus getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public List<RuleDefinition> getDefinitions() {
        return Collections.unmodifiableList(definitions);
    }
}
