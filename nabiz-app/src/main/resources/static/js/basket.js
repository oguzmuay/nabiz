import {apiFetch} from "./api.js";
import {escapeHtml, formatMoney, showFeedback} from "./ui.js";

const table = document.querySelector("#basket-table");
const body = document.querySelector("#basket-rows");
const empty = document.querySelector("#basket-empty");
const loading = document.querySelector("#basket-loading");
const feedback = document.querySelector("#basket-feedback");
const footer = document.querySelector("#basket-footer");

async function loadBasket() {
    try {
        const items = await apiFetch("/basket");
        const hasItems = items.length > 0;
        table.hidden = !hasItems;
        footer.hidden = !hasItems;
        empty.hidden = hasItems;
        body.innerHTML = items.map(item => `<tr>
            <td class="primary-cell">${escapeHtml(item.productName)}</td>
            <td class="secondary-text">${escapeHtml(item.campaignName)}</td>
            <td class="numeric">${escapeHtml(item.quantity)}</td>
            <td class="numeric">${escapeHtml(formatMoney(item.unitPrice))}</td>
            <td class="price numeric text-right">${escapeHtml(formatMoney(item.lineTotal))}</td>
        </tr>`).join("");
    } catch (error) {
        empty.hidden = true;
        showFeedback(feedback, error.message);
    } finally {
        loading.hidden = true;
    }
}

loadBasket();
