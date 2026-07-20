package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.controller.advice.RestExceptionHandler;
import com.caffeine.nabiz.exception.PricingAdminValidationException;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.CatalogView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleSetView;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ValidationView;
import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.security.SecurityConfig;
import com.caffeine.nabiz.service.PricingAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PricingAdminController.class)
@Import({SecurityConfig.class, RestExceptionHandler.class})
class PricingAdminControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PricingAdminService pricingAdminService;

    @Test
    void anonymousUserIsUnauthorizedAndRegularUserIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/pricing/catalog"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/pricing/catalog")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("user").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(pricingAdminService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminReceivesCatalogDtoWithoutPersistenceEntities() throws Exception {
        when(pricingAdminService.catalog()).thenReturn(new CatalogView(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        mockMvc.perform(get("/api/admin/pricing/catalog"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.conditionTypes").isArray())
                .andExpect(jsonPath("$.effectTypes").isArray())
                .andExpect(jsonPath("$.definitions").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void authenticatedAdminWriteDoesNotDependOnBrowserCsrfState() throws Exception {
        RuleSetView draft = new RuleSetView(
                7L, RuleSetStatus.DRAFT, Instant.parse("2026-07-19T00:00:00Z"),
                null, List.of(), new ValidationView(false, List.of()));
        when(pricingAdminService.createDraft()).thenReturn(draft);

        mockMvc.perform(post("/api/admin/pricing/rule-sets/drafts"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/admin/pricing/rule-sets/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void publishValidationIsReturnedAsStructuredUnprocessableEntity() throws Exception {
        var issue = new PricingAdminModels.ValidationIssue(
                "RULE_SET_EMPTY", "rules", "Yayınlamak için en az bir kural tanımı gerekir");
        doThrow(new PricingAdminValidationException(List.of(issue)))
                .when(pricingAdminService).publish(7L);

        mockMvc.perform(post("/api/admin/pricing/rule-sets/7/publish").with(csrf()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.validation[0].code").value("RULE_SET_EMPTY"))
                .andExpect(jsonPath("$.validation[0].path").value("rules"))
                .andExpect(jsonPath("$.validation[0].message")
                        .value("Yayınlamak için en az bir kural tanımı gerekir"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unknownConditionTypeIsRejectedBeforeItCanReachTheAdminService() throws Exception {
        mockMvc.perform(post("/api/admin/pricing/rule-sets/7/rules")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bilinmeyen koşul",
                                  "effectType": "FIXED_DISCOUNT",
                                  "effectValue": 10,
                                  "conditions": [{"dimension": "UNKNOWN_TYPE", "productId": 1}]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("İstek gövdesi okunamadı; alan tiplerini kontrol edin"));

        verifyNoInteractions(pricingAdminService);
    }

}
