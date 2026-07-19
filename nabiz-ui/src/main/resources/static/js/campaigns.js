import {apiFetch} from "./api.js";
import {escapeHtml, formatDate, formatMoney, hideFeedback, showFeedback} from "./ui.js";

const table = document.querySelector("#campaign-table");
const body = document.querySelector("#campaign-rows");
const empty = document.querySelector("#campaign-empty");
const loading = document.querySelector("#campaign-loading");
const feedback = document.querySelector("#campaign-feedback");
const canEditCampaigns = document.querySelector("#admin-campaign-actions") !== null;
const canReserveCampaigns = document.querySelector("#user-campaign-actions") !== null;

const typeLabels = {
    PERCENTAGE_DISCOUNT: "Yüzde indirim",
    FIXED_DISCOUNT: "Sabit indirim",
    FIXED_PRICE: "Sabit fiyat"
};

async function loadCampaigns() {
    loading.hidden = false;
    try {
        const response = await apiFetch("/campaigns");
        renderCampaigns(response.campaigns ?? []);
    } catch (error) {
        showFeedback(feedback, error.message);
    } finally {
        loading.hidden = true;
    }
}

function renderCampaigns(campaigns) {
    const hasCampaigns = campaigns.length > 0;
    table.hidden = !hasCampaigns;
    empty.hidden = hasCampaigns;
    body.innerHTML = campaigns.map(campaign => {
        const status = campaign.soldOut
            ? '<span class="badge cancelled">Tükendi</span>'
            : `<span class="badge ${campaign.active ? "paid" : "reserved"}">${campaign.active ? "Aktif" : "Pasif"}</span>`;
        const disabled = campaign.active ? "" : "disabled";
        const editAction = canEditCampaigns
            ? `<a class="btn btn-secondary btn-sm" href="/admin/campaigns/${encodeURIComponent(campaign.id)}/edit">Düzenle</a>`
            : "";
        const reserveAction = canReserveCampaigns
            ? `<button class="btn btn-sm reserve-button" type="button" data-campaign-id="${campaign.id}" ${disabled}>Sepete ekle</button>`
            : "";
        return `<tr>
            <td class="primary-cell">${escapeHtml(campaign.productName)}</td>
            <td>
                <span class="primary-cell">${escapeHtml(campaign.name)}</span>
                <span class="campaign-description">${escapeHtml(campaign.description)}</span>
            </td>
            <td class="secondary-text">${escapeHtml(typeLabels[campaign.type] || campaign.type)}</td>
            <td class="numeric">${escapeHtml(formatDiscount(campaign))}</td>
            <td class="numeric">${escapeHtml(formatMoney(campaign.basePrice))}</td>
            <td class="price numeric">${escapeHtml(formatMoney(campaign.effectivePrice))}</td>
            <td class="secondary-text">${escapeHtml(formatDate(campaign.startsAt))}</td>
            <td class="secondary-text">${escapeHtml(formatDate(campaign.endsAt))}</td>
            <td><span class="stock-value numeric">${escapeHtml(campaign.remainingStock)}</span></td>
            <td>${status}</td>
            <td class="text-right"><span class="campaign-actions">${editAction}${reserveAction}</span></td>
        </tr>`;
    }).join("");
}

function formatDiscount(campaign) {
    if (campaign.type === "PERCENTAGE_DISCOUNT") {
        return `%${Number(campaign.discountValue).toLocaleString("tr-TR")}`;
    }
    return formatMoney(campaign.discountValue);
}

body.addEventListener("click", async event => {
    const button = event.target.closest(".reserve-button");
    if (!button) return;

    button.disabled = true;
    hideFeedback(feedback);
    try {
        const response = await apiFetch(`/basket/reserve?campaignId=${encodeURIComponent(button.dataset.campaignId)}`, {
            method: "POST"
        });
        showFeedback(feedback, response.message, "success");
        await loadCampaigns();
    } catch (error) {
        showFeedback(feedback, error.message);
        button.disabled = false;
    }
});

const createdCampaignId = sessionStorage.getItem("createdCampaignId");
if (createdCampaignId) {
    sessionStorage.removeItem("createdCampaignId");
    showFeedback(feedback, `Kampanya oluşturuldu (ID: ${createdCampaignId}).`, "success");
}

const updatedCampaignId = sessionStorage.getItem("updatedCampaignId");
if (updatedCampaignId) {
    sessionStorage.removeItem("updatedCampaignId");
    showFeedback(feedback, `Kampanya güncellendi (ID: ${updatedCampaignId}).`, "success");
}

loadCampaigns();
