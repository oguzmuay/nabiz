import {apiFetch} from "./api.js";
import {hideFeedback, showFeedback} from "./ui.js";

const form = document.querySelector("#campaign-form");
const typeSelect = document.querySelector("#type");
const feedback = document.querySelector("#campaign-form-feedback");
const submitButton = form.querySelector('button[type="submit"]');
const campaignId = form.dataset.campaignId;

function toDateTimeLocal(instant) {
    return new Date(instant).toISOString().slice(0, 16);
}

async function loadCampaign() {
    try {
        const [options, campaign] = await Promise.all([
            apiFetch("/api/admin/campaign-options"),
            apiFetch(`/campaigns/${encodeURIComponent(campaignId)}`)
        ]);

        for (const campaignType of options.campaignTypes) {
            const option = document.createElement("option");
            option.value = campaignType.value;
            option.textContent = campaignType.label;
            typeSelect.append(option);
        }

        form.elements.productName.value = campaign.productName;
        form.elements.name.value = campaign.name;
        form.elements.description.value = campaign.description;
        form.elements.type.value = campaign.type;
        form.elements.discountValue.value = campaign.discountValue;
        form.elements.initialStock.value = campaign.remainingStock;
        form.elements.startsAt.value = toDateTimeLocal(campaign.startsAt);
        form.elements.endsAt.value = toDateTimeLocal(campaign.endsAt);
        submitButton.disabled = false;
    } catch (error) {
        showFeedback(feedback, error.message);
    }
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    hideFeedback(feedback);
    submitButton.disabled = true;

    const data = new FormData(form);
    const request = {
        name: data.get("name"),
        description: data.get("description"),
        type: data.get("type"),
        discountValue: Number(data.get("discountValue")),
        initialStock: Number(data.get("initialStock")),
        startsAt: `${data.get("startsAt")}:00Z`,
        endsAt: `${data.get("endsAt")}:00Z`
    };

    try {
        const campaign = await apiFetch(`/campaigns/${encodeURIComponent(campaignId)}`, {
            method: "PUT",
            body: request
        });
        sessionStorage.setItem("updatedCampaignId", campaign.id);
        window.location.assign("/ui/campaigns");
    } catch (error) {
        showFeedback(feedback, error.message);
        submitButton.disabled = false;
    }
});

loadCampaign();
