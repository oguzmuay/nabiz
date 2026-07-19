package com.caffeine.nabiz.pricing.persistence;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.ConditionDimension;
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
import jakarta.persistence.Table;

@Entity
@Table(name = "pricing_rule_condition")
public class RuleCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "rule_definition_id", nullable = false)
    private RuleDefinition ruleDefinition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConditionDimension dimension;

    @Enumerated(EnumType.STRING)
    private Segment segment;

    @Enumerated(EnumType.STRING)
    private ProductCategory category;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "product_id")
    private Long productId;

    protected RuleCondition() {
    }

    public static RuleCondition segment(Segment segment) {
        RuleCondition condition = new RuleCondition();
        condition.dimension = ConditionDimension.SEGMENT;
        condition.segment = java.util.Objects.requireNonNull(segment, "segment");
        return condition;
    }

    public static RuleCondition category(ProductCategory category) {
        RuleCondition condition = new RuleCondition();
        condition.dimension = ConditionDimension.CATEGORY;
        condition.category = java.util.Objects.requireNonNull(category, "category");
        return condition;
    }

    public static RuleCondition campaign(long campaignId) {
        if (campaignId <= 0) {
            throw new IllegalArgumentException("Kampanya kimliği pozitif olmalıdır");
        }
        RuleCondition condition = new RuleCondition();
        condition.dimension = ConditionDimension.CAMPAIGN;
        condition.campaignId = campaignId;
        return condition;
    }

    public static RuleCondition product(long productId) {
        if (productId <= 0) {
            throw new IllegalArgumentException("Ürün kimliği pozitif olmalıdır");
        }
        RuleCondition condition = new RuleCondition();
        condition.dimension = ConditionDimension.PRODUCT;
        condition.productId = productId;
        return condition;
    }

    void attachTo(RuleDefinition targetDefinition) {
        if (ruleDefinition != null && ruleDefinition != targetDefinition) {
            throw new IllegalStateException("Koşul başka bir kural tanımına bağlı");
        }
        ruleDefinition = targetDefinition;
    }

    void detachFrom(RuleDefinition sourceDefinition) {
        if (ruleDefinition == sourceDefinition) {
            ruleDefinition = null;
        }
    }

    public Long getId() {
        return id;
    }

    public ConditionDimension getDimension() {
        return dimension;
    }

    public Segment getSegment() {
        return segment;
    }

    public ProductCategory getCategory() {
        return category;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public Long getProductId() {
        return productId;
    }
}
