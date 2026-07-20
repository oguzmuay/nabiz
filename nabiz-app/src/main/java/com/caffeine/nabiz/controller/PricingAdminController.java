package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.CatalogView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ReorderInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleSetView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.WorkspaceView;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.service.PricingAdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/admin/pricing")
public class PricingAdminController {

    private final PricingAdminService pricingAdminService;

    public PricingAdminController(PricingAdminService pricingAdminService) {
        this.pricingAdminService = pricingAdminService;
    }

    @GetMapping("/catalog")
    public CatalogView catalog() {
        return pricingAdminService.catalog();
    }

    @GetMapping("/rule-sets")
    public WorkspaceView workspace() {
        return pricingAdminService.workspace();
    }

    @PostMapping("/rule-sets/drafts")
    public ResponseEntity<RuleSetView> createDraft() {
        RuleSetView draft = pricingAdminService.createDraft();
        return ResponseEntity.created(URI.create("/api/admin/pricing/rule-sets/" + draft.id())).body(draft);
    }

    @GetMapping("/rule-sets/{ruleSetId}")
    public RuleSetView ruleSet(@PathVariable long ruleSetId) {
        return pricingAdminService.getRuleSet(ruleSetId);
    }

    @DeleteMapping("/rule-sets/{ruleSetId}")
    public ResponseEntity<Void> cancelDraft(@PathVariable long ruleSetId) {
        pricingAdminService.cancelDraft(ruleSetId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/rule-sets/{ruleSetId}/rules")
    public ResponseEntity<RuleSetView> addRule(
            @PathVariable long ruleSetId,
            @RequestBody RuleInput input) {
        RuleSetView draft = pricingAdminService.addRule(ruleSetId, input);
        return ResponseEntity.created(URI.create("/api/admin/pricing/rule-sets/" + ruleSetId)).body(draft);
    }

    @PutMapping("/rule-sets/{ruleSetId}/rules/{ruleId}")
    public RuleSetView updateRule(
            @PathVariable long ruleSetId,
            @PathVariable long ruleId,
            @RequestBody RuleInput input) {
        return pricingAdminService.updateRule(ruleSetId, ruleId, input);
    }

    @DeleteMapping("/rule-sets/{ruleSetId}/rules/{ruleId}")
    public RuleSetView deleteRule(@PathVariable long ruleSetId, @PathVariable long ruleId) {
        return pricingAdminService.deleteRule(ruleSetId, ruleId);
    }

    @PutMapping("/rule-sets/{ruleSetId}/phases/{phase}/order")
    public RuleSetView reorder(
            @PathVariable long ruleSetId,
            @PathVariable RulePhase phase,
            @RequestBody ReorderInput input) {
        return pricingAdminService.reorder(ruleSetId, phase, input);
    }

    @PostMapping("/rule-sets/{ruleSetId}/publish")
    public RuleSetView publish(@PathVariable long ruleSetId) {
        return pricingAdminService.publish(ruleSetId);
    }
}
