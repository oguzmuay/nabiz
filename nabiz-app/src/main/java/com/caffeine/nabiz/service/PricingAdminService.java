package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.PricingAdminConflictException;
import com.caffeine.nabiz.exception.PricingAdminValidationException;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.CatalogView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ConditionInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ConditionView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ReferenceOption;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ReorderInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleSetSummary;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleSetView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.TypeOption;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ValidationIssue;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ValidationView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.WorkspaceView;
import com.caffeine.nabiz.model.entity.RuleCondition;
import com.caffeine.nabiz.model.entity.RuleDefinition;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.entity.RuleSetVersion;
import com.caffeine.nabiz.repository.RuleSetVersionRepository;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

@Service
public class PricingAdminService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final RuleSetVersionRepository ruleSetRepository;
    private final ProductRepository productRepository;
    private final CampaignRepository campaignRepository;
    private final EntityManager entityManager;

    public PricingAdminService(
            RuleSetVersionRepository ruleSetRepository,
            ProductRepository productRepository,
            CampaignRepository campaignRepository,
            EntityManager entityManager) {
        this.ruleSetRepository = ruleSetRepository;
        this.productRepository = productRepository;
        this.campaignRepository = campaignRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public CatalogView catalog() {
        List<ReferenceOption> products = productRepository.findAll(Sort.by("name")).stream()
                .map(product -> new ReferenceOption(product.getId(),
                        product.getCode() + " — " + product.getName()))
                .toList();
        List<ReferenceOption> campaigns = campaignRepository.findAll(Sort.by("name")).stream()
                .map(campaign -> new ReferenceOption(campaign.getId(), campaign.getName()))
                .toList();
        return new CatalogView(
                List.of(
                        new TypeOption<>(ConditionDimension.SEGMENT, "Müşteri segmenti"),
                        new TypeOption<>(ConditionDimension.CATEGORY, "Ürün kategorisi"),
                        new TypeOption<>(ConditionDimension.CAMPAIGN, "Kampanya"),
                        new TypeOption<>(ConditionDimension.PRODUCT, "Ürün")),
                List.of(
                        new TypeOption<>(RuleEffectType.PERCENTAGE_DISCOUNT, "Yüzde indirim"),
                        new TypeOption<>(RuleEffectType.FIXED_DISCOUNT, "Sabit tutar indirimi")),
                List.of(
                        new TypeOption<>(Segment.PREMIUM, "Premium"),
                        new TypeOption<>(Segment.CORPORATE, "Kurumsal")),
                java.util.Arrays.stream(ProductCategory.values())
                        .map(category -> new TypeOption<>(category, category.getTr()))
                        .toList(),
                campaigns,
                products);
    }

    @Transactional(readOnly = true)
    public WorkspaceView workspace() {
        RuleSetSummary active = ruleSetRepository.findByStatus(RuleSetStatus.ACTIVE)
                .map(this::summary)
                .orElse(null);
        RuleSetView draft = ruleSetRepository.findByStatus(RuleSetStatus.DRAFT)
                .map(this::view)
                .orElse(null);
        return new WorkspaceView(active, draft);
    }

    @Transactional
    public RuleSetView createDraft() {
        if (ruleSetRepository.findByStatus(RuleSetStatus.DRAFT).isPresent()) {
            throw new PricingAdminConflictException("Düzenlenmekte olan bir taslak zaten var");
        }

        RuleSetVersion draft = RuleSetVersion.draft();
        ruleSetRepository.findByStatus(RuleSetStatus.ACTIVE).ifPresent(active ->
                sortedRules(active).forEach(definition -> draft.addDefinition(copy(definition))));
        try {
            ruleSetRepository.saveAndFlush(draft);
        } catch (DataIntegrityViolationException exception) {
            throw new PricingAdminConflictException("Düzenlenmekte olan bir taslak zaten var");
        }
        return view(draft);
    }

    @Transactional(readOnly = true)
    public RuleSetView getRuleSet(long ruleSetId) {
        return view(findRuleSet(ruleSetId));
    }

    @Transactional
    public void cancelDraft(long ruleSetId) {
        RuleSetVersion draft = findDraft(ruleSetId);
        ruleSetRepository.delete(draft);
        ruleSetRepository.flush();
    }

    @Transactional
    public RuleSetView addRule(long ruleSetId, RuleInput input) {
        RuleSetVersion draft = findDraft(ruleSetId);
        List<ValidationIssue> issues = validateInput(input, "rule");
        requireValidInput(issues);
        RulePhase phase = phaseOf(input.conditions());
        RuleDefinition definition = new RuleDefinition(
                input.name(), phase, rulesIn(draft, phase).size(), input.effectType(), input.effectValue());
        input.conditions().stream().map(this::toCondition).forEach(definition::addCondition);
        draft.addDefinition(definition);
        ruleSetRepository.flush();
        return view(draft);
    }

    @Transactional
    public RuleSetView updateRule(long ruleSetId, long ruleId, RuleInput input) {
        RuleSetVersion draft = findDraft(ruleSetId);
        RuleDefinition definition = findRule(draft, ruleId);
        List<ValidationIssue> issues = validateInput(input, "rule");
        requireValidInput(issues);

        definition.changeName(input.name());
        definition.changeEffect(input.effectType(), input.effectValue());
        new ArrayList<>(definition.getConditions()).forEach(definition::removeCondition);

        // Hibernate executes collection inserts before orphan deletes in the same flush.
        // Persist the removals first so an unchanged condition value does not collide
        // with the rule's partial unique indexes when its replacement is inserted.
        ruleSetRepository.flush();

        input.conditions().stream().map(this::toCondition).forEach(definition::addCondition);
        definition.moveTo(phaseOf(input.conditions()), definition.getSortOrder());
        normalizeOrders(draft);
        ruleSetRepository.flush();
        return view(draft);
    }

    @Transactional
    public RuleSetView deleteRule(long ruleSetId, long ruleId) {
        RuleSetVersion draft = findDraft(ruleSetId);
        draft.removeDefinition(findRule(draft, ruleId));
        normalizeOrders(draft);
        ruleSetRepository.flush();
        return view(draft);
    }

    @Transactional
    public RuleSetView reorder(long ruleSetId, RulePhase phase, ReorderInput input) {
        RuleSetVersion draft = findDraft(ruleSetId);
        List<RuleDefinition> phaseRules = rulesIn(draft, phase);
        List<Long> requested = input == null || input.ruleIds() == null ? List.of() : input.ruleIds();
        Set<Long> distinct = new HashSet<>(requested);
        Set<Long> expected = phaseRules.stream().map(RuleDefinition::getId).collect(java.util.stream.Collectors.toSet());
        if (requested.size() != distinct.size() || !distinct.equals(expected)) {
            throw new IllegalArgumentException("Sıralama listesi fazdaki bütün kuralları tam bir kez içermelidir");
        }
        java.util.Map<Long, RuleDefinition> byId = phaseRules.stream()
                .collect(java.util.stream.Collectors.toMap(RuleDefinition::getId, Function.identity()));
        for (int index = 0; index < requested.size(); index++) {
            byId.get(requested.get(index)).moveTo(phase, index);
        }
        ruleSetRepository.flush();
        return view(draft);
    }

    @Transactional
    public RuleSetView publish(long ruleSetId) {
        RuleSetVersion draft = findDraftForUpdate(ruleSetId);
        ValidationView validation = validate(draft);
        if (!validation.valid()) {
            throw new PricingAdminValidationException(validation.issues());
        }

        ruleSetRepository.findByStatusForUpdate(RuleSetStatus.ACTIVE).ifPresent(active -> {
            active.markHistorical();
            ruleSetRepository.flush();
        });
        try {
            draft.activate();
            ruleSetRepository.flush();
            entityManager.refresh(draft);
        } catch (DataIntegrityViolationException exception) {
            throw new PricingAdminConflictException("Başka bir yayın işlemi önce tamamlandı; ekranı yenileyin");
        }
        return view(draft);
    }

    private RuleSetVersion findRuleSet(long id) {
        return ruleSetRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Kural seti bulunamadı: " + id));
    }

    private RuleSetVersion findDraft(long id) {
        RuleSetVersion ruleSet = findRuleSet(id);
        requireDraft(ruleSet);
        return ruleSet;
    }

    private RuleSetVersion findDraftForUpdate(long id) {
        RuleSetVersion ruleSet = ruleSetRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Kural seti bulunamadı: " + id));
        requireDraft(ruleSet);
        return ruleSet;
    }

    private void requireDraft(RuleSetVersion ruleSet) {
        if (ruleSet.getStatus() != RuleSetStatus.DRAFT) {
            throw new PricingAdminConflictException("Yalnız DRAFT kural seti değiştirilebilir");
        }
    }

    private RuleDefinition findRule(RuleSetVersion ruleSet, long ruleId) {
        return ruleSet.getDefinitions().stream()
                .filter(rule -> Objects.equals(rule.getId(), ruleId))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Kural tanımı bulunamadı: " + ruleId));
    }

    private RuleDefinition copy(RuleDefinition source) {
        RuleDefinition copy = new RuleDefinition(
                source.getName(), source.getPhase(), source.getSortOrder(),
                source.getEffectType(), source.getEffectValue());
        source.getConditions().stream().map(this::copy).forEach(copy::addCondition);
        return copy;
    }

    private RuleCondition copy(RuleCondition source) {
        return switch (source.getDimension()) {
            case SEGMENT -> RuleCondition.segment(source.getSegment());
            case CATEGORY -> RuleCondition.category(source.getCategory());
            case CAMPAIGN -> RuleCondition.campaign(source.getCampaignId());
            case PRODUCT -> RuleCondition.product(source.getProductId());
        };
    }

    private RuleCondition toCondition(ConditionInput input) {
        return switch (input.dimension()) {
            case SEGMENT -> RuleCondition.segment(input.segment());
            case CATEGORY -> RuleCondition.category(input.category());
            case CAMPAIGN -> RuleCondition.campaign(input.campaignId());
            case PRODUCT -> RuleCondition.product(input.productId());
        };
    }

    private RulePhase phaseOf(List<ConditionInput> conditions) {
        return conditions.stream().allMatch(condition -> condition.dimension() == ConditionDimension.SEGMENT)
                ? RulePhase.BASKET
                : RulePhase.LINE;
    }

    private List<RuleDefinition> rulesIn(RuleSetVersion ruleSet, RulePhase phase) {
        return sortedRules(ruleSet).stream().filter(rule -> rule.getPhase() == phase).toList();
    }

    private List<RuleDefinition> sortedRules(RuleSetVersion ruleSet) {
        return ruleSet.getDefinitions().stream()
                .sorted(Comparator.comparing(RuleDefinition::getPhase)
                        .thenComparingInt(RuleDefinition::getSortOrder)
                        .thenComparing(rule -> rule.getId() == null ? Long.MAX_VALUE : rule.getId()))
                .toList();
    }

    private void normalizeOrders(RuleSetVersion draft) {
        for (RulePhase phase : RulePhase.values()) {
            List<RuleDefinition> rules = rulesIn(draft, phase);
            for (int index = 0; index < rules.size(); index++) {
                rules.get(index).moveTo(phase, index);
            }
        }
    }

    private List<ValidationIssue> validateInput(RuleInput input, String path) {
        List<ValidationIssue> issues = new ArrayList<>();
        if (input == null) {
            issues.add(issue("RULE_REQUIRED", path, "Kural bilgisi zorunludur"));
            return issues;
        }
        if (input.name() == null || input.name().isBlank()) {
            issues.add(issue("NAME_REQUIRED", path + ".name", "Kural adı boş olamaz"));
        } else if (input.name().strip().length() > 255) {
            issues.add(issue("NAME_TOO_LONG", path + ".name", "Kural adı 255 karakteri aşamaz"));
        }
        validateEffect(input.effectType(), input.effectValue(), path, issues);
        if (input.conditions() == null || input.conditions().isEmpty()) {
            issues.add(issue("CONDITION_REQUIRED", path + ".conditions", "En az bir koşul seçilmelidir"));
        } else {
            Set<String> conditionKeys = new HashSet<>();
            for (int index = 0; index < input.conditions().size(); index++) {
                validateCondition(input.conditions().get(index), path + ".conditions[" + index + "]",
                        conditionKeys, issues);
            }
        }
        return issues;
    }

    private ValidationView validate(RuleSetVersion ruleSet) {
        List<ValidationIssue> issues = new ArrayList<>();
        List<RuleDefinition> rules = sortedRules(ruleSet);
        if (rules.isEmpty()) {
            issues.add(issue("RULE_SET_EMPTY", "rules", "Yayınlamak için en az bir kural tanımı gerekir"));
        }
        for (RuleDefinition rule : rules) {
            String path = "rules[" + rule.getId() + "]";
            validateEffect(rule.getEffectType(), rule.getEffectValue(), path, issues);
            Set<String> keys = new HashSet<>();
            if (rule.getConditions().isEmpty()) {
                issues.add(issue("CONDITION_REQUIRED", path + ".conditions", "En az bir koşul seçilmelidir"));
            }
            for (int index = 0; index < rule.getConditions().size(); index++) {
                validateCondition(rule.getConditions().get(index),
                        path + ".conditions[" + index + "]", keys, issues);
            }
            RulePhase expectedPhase = rule.getConditions().stream()
                    .allMatch(condition -> condition.getDimension() == ConditionDimension.SEGMENT)
                    ? RulePhase.BASKET : RulePhase.LINE;
            if (rule.getPhase() != expectedPhase) {
                issues.add(issue("PHASE_MISMATCH", path + ".phase",
                        "Kuralın fazı koşullarının etki alanıyla uyuşmuyor"));
            }
        }
        for (RulePhase phase : RulePhase.values()) {
            List<RuleDefinition> phaseRules = rulesIn(ruleSet, phase);
            for (int index = 0; index < phaseRules.size(); index++) {
                if (phaseRules.get(index).getSortOrder() != index) {
                    issues.add(issue("ORDER_GAP", "rules." + phase,
                            "Faz sırası 0'dan başlamalı ve kesintisiz ilerlemelidir"));
                    break;
                }
            }
        }
        return new ValidationView(issues.isEmpty(), List.copyOf(issues));
    }

    private void validateEffect(
            RuleEffectType type,
            BigDecimal value,
            String path,
            List<ValidationIssue> issues) {
        if (type == null) {
            issues.add(issue("EFFECT_TYPE_REQUIRED", path + ".effectType", "Etki tipi zorunludur"));
        }
        if (value == null) {
            issues.add(issue("EFFECT_VALUE_REQUIRED", path + ".effectValue", "Etki değeri zorunludur"));
        } else if (value.signum() < 0
                || (type == RuleEffectType.PERCENTAGE_DISCOUNT && value.compareTo(ONE_HUNDRED) > 0)) {
            issues.add(issue("EFFECT_VALUE_INVALID", path + ".effectValue",
                    "Etki değeri seçilen etki tipi için geçersiz"));
        } else {
            BigDecimal normalized = value.stripTrailingZeros();
            int decimalDigits = Math.max(0, normalized.scale());
            int integerDigits = normalized.precision() - normalized.scale();
            if (decimalDigits > 4 || integerDigits > 15) {
                issues.add(issue("EFFECT_VALUE_PRECISION", path + ".effectValue",
                        "Etki değeri en fazla 15 tam ve 4 ondalık basamak taşıyabilir"));
            }
        }
    }

    private void validateCondition(
            ConditionInput condition,
            String path,
            Set<String> keys,
            List<ValidationIssue> issues) {
        if (condition == null || condition.dimension() == null) {
            issues.add(issue("CONDITION_TYPE_REQUIRED", path + ".dimension", "Koşul tipi zorunludur"));
            return;
        }
        Object value = switch (condition.dimension()) {
            case SEGMENT -> condition.segment();
            case CATEGORY -> condition.category();
            case CAMPAIGN -> condition.campaignId();
            case PRODUCT -> condition.productId();
        };
        long populatedValues = java.util.stream.Stream.of(
                condition.segment(), condition.category(), condition.campaignId(), condition.productId())
                .filter(Objects::nonNull).count();
        if (value == null || populatedValues != 1) {
            issues.add(issue("CONDITION_VALUE_INVALID", path,
                    "Koşul yalnızca seçilen tipe ait tek bir değer taşımalıdır"));
            return;
        }
        validateReference(condition.dimension(), value, path, issues);
        if (!keys.add(condition.dimension() + ":" + value)) {
            issues.add(issue("CONDITION_DUPLICATE", path, "Aynı koşul değeri bir kuralda tekrarlanamaz"));
        }
    }

    private void validateCondition(
            RuleCondition condition,
            String path,
            Set<String> keys,
            List<ValidationIssue> issues) {
        Object value = switch (condition.getDimension()) {
            case SEGMENT -> condition.getSegment();
            case CATEGORY -> condition.getCategory();
            case CAMPAIGN -> condition.getCampaignId();
            case PRODUCT -> condition.getProductId();
        };
        if (value == null) {
            issues.add(issue("CONDITION_VALUE_INVALID", path, "Koşul değeri eksik"));
            return;
        }
        validateReference(condition.getDimension(), value, path, issues);
        if (!keys.add(condition.getDimension() + ":" + value)) {
            issues.add(issue("CONDITION_DUPLICATE", path, "Aynı koşul değeri bir kuralda tekrarlanamaz"));
        }
    }

    private void validateReference(
            ConditionDimension dimension,
            Object value,
            String path,
            List<ValidationIssue> issues) {
        boolean exists = switch (dimension) {
            case SEGMENT, CATEGORY -> true;
            case CAMPAIGN -> value instanceof Long id && id > 0 && campaignRepository.existsById(id);
            case PRODUCT -> value instanceof Long id && id > 0 && productRepository.existsById(id);
        };
        if (!exists) {
            issues.add(issue("REFERENCE_NOT_FOUND", path, "Koşulun referans verdiği kayıt bulunamadı"));
        }
    }

    private void requireValidInput(List<ValidationIssue> issues) {
        if (!issues.isEmpty()) {
            throw new PricingAdminValidationException("Kural tanımındaki alanları kontrol edin", issues);
        }
    }

    private ValidationIssue issue(String code, String path, String message) {
        return new ValidationIssue(code, path, message);
    }

    private RuleSetSummary summary(RuleSetVersion ruleSet) {
        return new RuleSetSummary(ruleSet.getId(), ruleSet.getStatus(), ruleSet.getCreatedAt(),
                ruleSet.getPublishedAt(), ruleSet.getDefinitions().size());
    }

    private RuleSetView view(RuleSetVersion ruleSet) {
        List<RuleView> rules = sortedRules(ruleSet).stream().map(this::view).toList();
        return new RuleSetView(ruleSet.getId(), ruleSet.getStatus(), ruleSet.getCreatedAt(),
                ruleSet.getPublishedAt(), rules, validate(ruleSet));
    }

    private RuleView view(RuleDefinition definition) {
        return new RuleView(
                definition.getId(), definition.getName(), definition.getPhase(), definition.getSortOrder(),
                definition.getEffectType(), definition.getEffectValue(),
                definition.getConditions().stream().map(this::view).toList());
    }

    private ConditionView view(RuleCondition condition) {
        return new ConditionView(condition.getDimension(), condition.getSegment(), condition.getCategory(),
                condition.getCampaignId(), condition.getProductId());
    }
}
