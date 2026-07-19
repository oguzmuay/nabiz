import {apiFetch} from "./api.js";
import {escapeHtml, formatDate, hideFeedback, showFeedback} from "./ui.js";

const elements = {
    feedback: document.querySelector("#pricing-feedback"),
    loading: document.querySelector("#pricing-loading"),
    workspace: document.querySelector("#pricing-workspace"),
    activeStatus: document.querySelector("#active-rule-set-status"),
    activeSummary: document.querySelector("#active-rule-set-summary"),
    draftEmpty: document.querySelector("#draft-empty"),
    draftEditor: document.querySelector("#draft-editor"),
    draftMeta: document.querySelector("#draft-meta"),
    validation: document.querySelector("#draft-validation"),
    lineRules: document.querySelector("#line-rules"),
    basketRules: document.querySelector("#basket-rules"),
    createDraft: document.querySelector("#create-draft"),
    cancelDraft: document.querySelector("#cancel-draft"),
    publishDraft: document.querySelector("#publish-draft"),
    form: document.querySelector("#rule-form"),
    formTitle: document.querySelector("#rule-form-title"),
    name: document.querySelector("#rule-name"),
    effectType: document.querySelector("#effect-type"),
    effectValue: document.querySelector("#effect-value"),
    conditionRows: document.querySelector("#condition-rows"),
    addCondition: document.querySelector("#add-condition"),
    clearForm: document.querySelector("#clear-rule-form"),
    saveRule: document.querySelector("#save-rule")
};

const state = {
    catalog: null,
    active: null,
    draft: null,
    editingRuleId: null
};
let conditionRowSequence = 0;

function optionMarkup(options, selected) {
    return options.map(option => `<option value="${escapeHtml(option.value)}"
        ${String(option.value) === String(selected) ? "selected" : ""}>${escapeHtml(option.label)}</option>`).join("");
}

function conditionOptions(dimension) {
    if (dimension === "SEGMENT") return state.catalog.segments;
    if (dimension === "CATEGORY") return state.catalog.categories;
    if (dimension === "CAMPAIGN") return state.catalog.campaigns;
    if (dimension === "PRODUCT") return state.catalog.products;
    return [];
}

function conditionValue(condition) {
    if (!condition) return null;
    if (condition.dimension === "SEGMENT") return condition.segment;
    if (condition.dimension === "CATEGORY") return condition.category;
    if (condition.dimension === "CAMPAIGN") return condition.campaignId;
    return condition.productId;
}

function addConditionRow(condition = null) {
    const dimension = condition?.dimension || state.catalog.conditionTypes[0].value;
    conditionRowSequence += 1;
    const dimensionId = `condition-dimension-${conditionRowSequence}`;
    const valueId = `condition-value-${conditionRowSequence}`;
    const row = document.createElement("div");
    row.className = "condition-row";
    row.innerHTML = `
        <div class="field">
            <label for="${dimensionId}">Koşul tipi</label>
            <select id="${dimensionId}" class="condition-dimension" required>${optionMarkup(state.catalog.conditionTypes, dimension)}</select>
        </div>
        <div class="field">
            <label for="${valueId}">Değer</label>
            <select id="${valueId}" class="condition-value" required></select>
        </div>
        <button class="btn btn-secondary btn-sm remove-condition" type="button" aria-label="Koşulu kaldır">Kaldır</button>`;
    const dimensionSelect = row.querySelector(".condition-dimension");
    const valueSelect = row.querySelector(".condition-value");
    const renderValues = selected => {
        const options = conditionOptions(dimensionSelect.value);
        valueSelect.innerHTML = options.length
            ? optionMarkup(options, selected)
            : `<option value="" disabled selected>Seçenek bulunamadı</option>`;
    };
    dimensionSelect.addEventListener("change", () => renderValues(null));
    row.querySelector(".remove-condition").addEventListener("click", () => {
        row.remove();
        if (!elements.conditionRows.children.length) addConditionRow();
    });
    renderValues(conditionValue(condition));
    elements.conditionRows.append(row);
}

function conditionLabel(condition) {
    const type = state.catalog.conditionTypes.find(option => option.value === condition.dimension)?.label;
    const value = conditionOptions(condition.dimension)
        .find(option => String(option.value) === String(conditionValue(condition)))?.label;
    return `${type || condition.dimension}: ${value || conditionValue(condition)}`;
}

function effectLabel(rule) {
    const label = state.catalog.effectTypes.find(option => option.value === rule.effectType)?.label || rule.effectType;
    return `${label}: ${rule.effectValue}`;
}

function renderActive() {
    if (!state.active) {
        elements.activeStatus.textContent = "YOK";
        elements.activeStatus.className = "badge reserved";
        elements.activeSummary.innerHTML = `<p class="muted">Henüz aktif bir kural seti yayınlanmadı. İlk taslak boş başlayacaktır.</p>`;
        return;
    }
    elements.activeStatus.textContent = state.active.status;
    elements.activeStatus.className = "badge paid";
    elements.activeSummary.innerHTML = `<div class="pricing-summary-grid">
        <div><span class="meta-label">Sürüm</span><span class="meta-value">#${escapeHtml(state.active.id)}</span></div>
        <div><span class="meta-label">Kural sayısı</span><span class="meta-value">${escapeHtml(state.active.ruleCount)}</span></div>
        <div><span class="meta-label">Yayın zamanı</span><span class="meta-value">${escapeHtml(formatDate(state.active.publishedAt))}</span></div>
    </div>`;
}

function ruleMarkup(rule, phaseRules) {
    const index = phaseRules.findIndex(candidate => candidate.id === rule.id);
    const conditions = rule.conditions.map(condition => `<li>${escapeHtml(conditionLabel(condition))}</li>`).join("");
    return `<article class="pricing-rule" data-rule-id="${escapeHtml(rule.id)}">
        <div class="pricing-rule-copy">
            <span class="pricing-order">${index + 1}</span>
            <div>
                <h4>${escapeHtml(rule.name)}</h4>
                <p>${escapeHtml(effectLabel(rule))}</p>
                <ul>${conditions}</ul>
            </div>
        </div>
        <div class="pricing-rule-actions">
            <button class="btn btn-secondary btn-sm move-up" type="button" ${index === 0 ? "disabled" : ""}>Yukarı</button>
            <button class="btn btn-secondary btn-sm move-down" type="button" ${index === phaseRules.length - 1 ? "disabled" : ""}>Aşağı</button>
            <button class="btn btn-secondary btn-sm edit-rule" type="button">Düzenle</button>
            <button class="btn btn-secondary btn-sm delete-rule" type="button">Sil</button>
        </div>
    </article>`;
}

function renderPhase(container, phase) {
    const rules = state.draft.rules.filter(rule => rule.phase === phase);
    container.innerHTML = rules.length
        ? rules.map(rule => ruleMarkup(rule, rules)).join("")
        : `<div class="empty-state pricing-phase-empty"><p>Bu fazda henüz kural yok.</p></div>`;
    container.querySelectorAll(".pricing-rule").forEach(article => {
        const id = Number(article.dataset.ruleId);
        article.querySelector(".move-up")?.addEventListener("click", () => moveRule(phase, id, -1));
        article.querySelector(".move-down")?.addEventListener("click", () => moveRule(phase, id, 1));
        article.querySelector(".edit-rule").addEventListener("click", () => editRule(id));
        article.querySelector(".delete-rule").addEventListener("click", () => deleteRule(id));
    });
}

function renderValidation() {
    const validation = state.draft.validation;
    elements.publishDraft.disabled = !validation.valid;
    if (validation.valid) {
        elements.validation.innerHTML = `<div class="notice notice-success">Taslak sunucu doğrulamasından geçti ve yayınlanmaya hazır.</div>`;
        return;
    }
    elements.validation.innerHTML = `<div class="pricing-validation" role="alert">
        <strong>Yayınlamadan önce ${escapeHtml(validation.issues.length)} sorun çözülmeli:</strong>
        <ul>${validation.issues.map(issue => `<li>${escapeHtml(issue.message)}</li>`).join("")}</ul>
    </div>`;
}

function renderDraft() {
    elements.draftEmpty.hidden = Boolean(state.draft);
    elements.draftEditor.hidden = !state.draft;
    if (!state.draft) return;
    elements.draftMeta.textContent = `#${state.draft.id} · ${formatDate(state.draft.createdAt)} · ${state.draft.rules.length} kural`;
    renderValidation();
    renderPhase(elements.lineRules, "LINE");
    renderPhase(elements.basketRules, "BASKET");
}

function render() {
    renderActive();
    renderDraft();
}

function resetForm() {
    state.editingRuleId = null;
    elements.form.reset();
    elements.formTitle.textContent = "Yeni kural tanımı";
    elements.saveRule.textContent = "Kuralı ekle";
    elements.effectType.innerHTML = optionMarkup(state.catalog.effectTypes, null);
    elements.conditionRows.innerHTML = "";
    addConditionRow();
}

function editRule(id) {
    const rule = state.draft.rules.find(candidate => candidate.id === id);
    if (!rule) return;
    state.editingRuleId = id;
    elements.formTitle.textContent = "Kural tanımını düzenle";
    elements.saveRule.textContent = "Değişiklikleri kaydet";
    elements.name.value = rule.name;
    elements.effectType.value = rule.effectType;
    elements.effectValue.value = rule.effectValue;
    elements.conditionRows.innerHTML = "";
    rule.conditions.forEach(addConditionRow);
    elements.form.scrollIntoView({behavior: "smooth", block: "start"});
    elements.name.focus({preventScroll: true});
}

function serializeRule() {
    const conditions = [...elements.conditionRows.querySelectorAll(".condition-row")].map(row => {
        const dimension = row.querySelector(".condition-dimension").value;
        const value = row.querySelector(".condition-value").value;
        const condition = {dimension, segment: null, category: null, campaignId: null, productId: null};
        if (dimension === "SEGMENT") condition.segment = value;
        if (dimension === "CATEGORY") condition.category = value;
        if (dimension === "CAMPAIGN") condition.campaignId = Number(value);
        if (dimension === "PRODUCT") condition.productId = Number(value);
        return condition;
    });
    return {
        name: elements.name.value,
        effectType: elements.effectType.value,
        effectValue: Number(elements.effectValue.value),
        conditions
    };
}

async function mutate(action, successMessage) {
    hideFeedback(elements.feedback);
    try {
        const result = await action();
        if (result) state.draft = result;
        render();
        showFeedback(elements.feedback, successMessage, "success");
        return true;
    } catch (error) {
        showFeedback(elements.feedback, error.message);
        return false;
    }
}

async function moveRule(phase, id, direction) {
    const ids = state.draft.rules.filter(rule => rule.phase === phase).map(rule => rule.id);
    const index = ids.indexOf(id);
    const target = index + direction;
    if (index < 0 || target < 0 || target >= ids.length) return;
    [ids[index], ids[target]] = [ids[target], ids[index]];
    await mutate(() => apiFetch(
        `/api/admin/pricing/rule-sets/${state.draft.id}/phases/${phase}/order`,
        {method: "PUT", body: {ruleIds: ids}}), "Kural sırası güncellendi.");
}

async function deleteRule(id) {
    const rule = state.draft.rules.find(candidate => candidate.id === id);
    if (!window.confirm(`“${rule.name}” kuralını taslaktan silmek istiyor musunuz?`)) return;
    const ok = await mutate(() => apiFetch(
        `/api/admin/pricing/rule-sets/${state.draft.id}/rules/${id}`,
        {method: "DELETE"}), "Kural taslaktan silindi.");
    if (ok && state.editingRuleId === id) resetForm();
}

elements.addCondition.addEventListener("click", () => addConditionRow());
elements.clearForm.addEventListener("click", resetForm);

elements.form.addEventListener("submit", async event => {
    event.preventDefault();
    elements.saveRule.disabled = true;
    const id = state.editingRuleId;
    const url = id
        ? `/api/admin/pricing/rule-sets/${state.draft.id}/rules/${id}`
        : `/api/admin/pricing/rule-sets/${state.draft.id}/rules`;
    const ok = await mutate(
        () => apiFetch(url, {method: id ? "PUT" : "POST", body: serializeRule()}),
        id ? "Kural güncellendi." : "Kural taslağa eklendi.");
    elements.saveRule.disabled = false;
    if (ok) resetForm();
});

elements.createDraft.addEventListener("click", async () => {
    elements.createDraft.disabled = true;
    const ok = await mutate(
        () => apiFetch("/api/admin/pricing/rule-sets/drafts", {method: "POST"}),
        "Taslak oluşturuldu.");
    elements.createDraft.disabled = false;
    if (ok) resetForm();
});

elements.cancelDraft.addEventListener("click", async () => {
    if (!window.confirm("Taslağı ve yayınlanmamış bütün değişiklikleri iptal etmek istiyor musunuz?")) return;
    const draftId = state.draft.id;
    const ok = await mutate(async () => {
        await apiFetch(`/api/admin/pricing/rule-sets/${draftId}`, {method: "DELETE"});
        state.draft = null;
        return null;
    }, "Taslak iptal edildi.");
    if (ok) resetForm();
});

elements.publishDraft.addEventListener("click", async () => {
    if (!window.confirm("Doğrulanmış taslağı aktif fiyat kuralı sürümü olarak yayınlamak istiyor musunuz?")) return;
    elements.publishDraft.disabled = true;
    const ok = await mutate(async () => {
        await apiFetch(`/api/admin/pricing/rule-sets/${state.draft.id}/publish`, {method: "POST"});
        const workspace = await apiFetch("/api/admin/pricing/rule-sets");
        state.active = workspace.active;
        state.draft = workspace.draft;
        return null;
    }, "Kural seti atomik olarak yayınlandı.");
    if (!ok && state.draft) elements.publishDraft.disabled = !state.draft.validation.valid;
    if (ok) resetForm();
});

async function load() {
    try {
        const [catalog, workspace] = await Promise.all([
            apiFetch("/api/admin/pricing/catalog"),
            apiFetch("/api/admin/pricing/rule-sets")
        ]);
        state.catalog = catalog;
        state.active = workspace.active;
        state.draft = workspace.draft;
        elements.effectType.innerHTML = optionMarkup(catalog.effectTypes, null);
        resetForm();
        render();
        elements.workspace.hidden = false;
    } catch (error) {
        showFeedback(elements.feedback, error.message);
    } finally {
        elements.loading.hidden = true;
    }
}

load();
