package com.caffeine.nabiz.ui.backend;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.caffeine.nabiz.ui.backend.BackendDtos.*;

/** Maps each browser-facing business route to its UI-owned REST contract. */
@Component
public class BackendContractRegistry {

    Optional<Contract> find(HttpMethod method, String path) {
        if (method == HttpMethod.GET && path.equals("/campaigns")) {
            return contract(null, CampaignList.class);
        }
        if (method == HttpMethod.GET && path.matches("/campaigns/\\d+")) {
            return contract(null, Campaign.class);
        }
        if (method == HttpMethod.POST && path.equals("/campaigns")) {
            return contract(CampaignMutation.class, Campaign.class);
        }
        if (method == HttpMethod.PUT && path.matches("/campaigns/\\d+")) {
            return contract(CampaignMutation.class, Campaign.class);
        }
        if (method == HttpMethod.GET && path.equals("/basket")) {
            return contract(null, BasketQuote.class);
        }
        if (method == HttpMethod.POST
                && (path.equals("/basket/reserve") || path.equals("/basket/pay"))) {
            return contract(null, MessageResponse.class);
        }
        if (method == HttpMethod.GET && path.equals("/orders")) {
            return contract(null, MessageResponse.class);
        }
        if (method == HttpMethod.GET && path.equals("/api/admin/campaign-options")) {
            return contract(null, CampaignOptions.class);
        }
        if (method == HttpMethod.GET && path.equals("/api/admin/orders")) {
            return contract(null, Order[].class);
        }
        if (method == HttpMethod.GET && path.equals("/api/admin/reports")) {
            return contract(null, Report[].class);
        }
        if (method == HttpMethod.POST && path.equals("/api/admin/reports")) {
            return contract(null, Report.class);
        }
        if (method == HttpMethod.GET && path.matches("/api/admin/reports/\\d+")) {
            return contract(null, Report.class);
        }
        return pricingContract(method, path);
    }

    private Optional<Contract> pricingContract(HttpMethod method, String path) {
        if (method == HttpMethod.GET && path.equals("/api/admin/pricing/catalog")) {
            return contract(null, PricingCatalog.class);
        }
        if (method == HttpMethod.GET && path.equals("/api/admin/pricing/rule-sets")) {
            return contract(null, PricingWorkspace.class);
        }
        if (method == HttpMethod.POST && path.equals("/api/admin/pricing/rule-sets/drafts")) {
            return contract(null, PricingRuleSet.class);
        }
        if (method == HttpMethod.GET && path.matches("/api/admin/pricing/rule-sets/\\d+")) {
            return contract(null, PricingRuleSet.class);
        }
        if (method == HttpMethod.DELETE && path.matches("/api/admin/pricing/rule-sets/\\d+")) {
            return contract(null, null);
        }
        if (method == HttpMethod.POST && path.matches("/api/admin/pricing/rule-sets/\\d+/rules")) {
            return contract(PricingRuleInput.class, PricingRuleSet.class);
        }
        if ((method == HttpMethod.PUT || method == HttpMethod.DELETE)
                && path.matches("/api/admin/pricing/rule-sets/\\d+/rules/\\d+")) {
            return contract(method == HttpMethod.PUT ? PricingRuleInput.class : null, PricingRuleSet.class);
        }
        if (method == HttpMethod.PUT
                && path.matches("/api/admin/pricing/rule-sets/\\d+/phases/[A-Z_]+/order")) {
            return contract(PricingReorder.class, PricingRuleSet.class);
        }
        if (method == HttpMethod.POST && path.matches("/api/admin/pricing/rule-sets/\\d+/publish")) {
            return contract(null, PricingRuleSet.class);
        }
        return Optional.empty();
    }

    private Optional<Contract> contract(Class<?> requestType, Class<?> responseType) {
        return Optional.of(new Contract(requestType, responseType));
    }

    record Contract(Class<?> requestType, Class<?> responseType) {
    }
}
