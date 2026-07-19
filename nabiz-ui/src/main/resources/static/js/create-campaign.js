import {apiFetch} from "./api.js";
import {formatMoney, hideFeedback, showFeedback} from "./ui.js";

const form = document.querySelector("#campaign-form");
const productSelect = document.querySelector("#productId");
const typeSelect = document.querySelector("#type");
const feedback = document.querySelector("#campaign-form-feedback");
const submitButton = form.querySelector('button[type="submit"]');

async function loadOptions() {
    try {
        const options = await apiFetch("/api/admin/campaign-options");
        for (const product of options.products) {
            const option = document.createElement("option");
            option.value = product.id;
            option.textContent = `${product.name} · ${product.code} · ${formatMoney(product.basePrice)}`;
            productSelect.append(option);
        }
        for (const campaignType of options.campaignTypes) {
            const option = document.createElement("option");
            option.value = campaignType.value;
            option.textContent = campaignType.label;
            typeSelect.append(option);
        }
        submitButton.disabled = false;
    } catch (error) {
        showFeedback(feedback, error.message);
    }
}

const startsAt = new Date();
startsAt.setSeconds(0, 0);
const endsAt = new Date(startsAt);
endsAt.setDate(endsAt.getDate() + 7);
form.elements.startsAt.value = startsAt.toISOString().slice(0, 16);
form.elements.endsAt.value = endsAt.toISOString().slice(0, 16);

form.addEventListener("submit", async event => {
    event.preventDefault();
    hideFeedback(feedback);
    submitButton.disabled = true;

    const data = new FormData(form);
    const request = {
        productId: Number(data.get("productId")),
        name: data.get("name"),
        description: data.get("description"),
        type: data.get("type"),
        discountValue: Number(data.get("discountValue")),
        initialStock: Number(data.get("initialStock")),
        startsAt: `${data.get("startsAt")}:00Z`,
        endsAt: `${data.get("endsAt")}:00Z`
    };

    try {
        const campaign = await apiFetch("/campaigns", {method: "POST", body: request});
        sessionStorage.setItem("createdCampaignId", campaign.id);
        window.location.assign("/ui/campaigns");
    } catch (error) {
        showFeedback(feedback, error.message);
        submitButton.disabled = false;
    }
});

loadOptions();
