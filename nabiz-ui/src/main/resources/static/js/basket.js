import {apiFetch} from "./api.js";
import {escapeHtml, formatMoney, showFeedback} from "./ui.js";

const content = document.querySelector("#basket-content");
const lines = document.querySelector("#basket-lines");
const empty = document.querySelector("#basket-empty");
const loading = document.querySelector("#basket-loading");
const feedback = document.querySelector("#basket-feedback");
const revision = document.querySelector("#quote-revision");
const version = document.querySelector("#quote-version");
const basketAdjustments = document.querySelector("#basket-adjustments");
const basketAdjustmentList = document.querySelector("#basket-adjustment-list");
const payButton = document.querySelector("#pay-button");

const money = value => escapeHtml(formatMoney(value));
const discount = value => Number(value) === 0 ? formatMoney(0) : `−${formatMoney(Math.abs(Number(value)))}`;

function adjustmentMarkup(adjustment) {
    return `<div class="price-adjustment">
        <span><span class="adjustment-mark" aria-hidden="true">↓</span>${escapeHtml(adjustment.ruleName)}</span>
        <strong>${escapeHtml(discount(adjustment.amount))}</strong>
    </div>`;
}

function lineMarkup(line) {
    const changed = Number(line.initialTotal) !== Number(line.finalTotal);
    const adjustments = line.adjustments.length
        ? `<div class="line-adjustments">${line.adjustments.map(adjustmentMarkup).join("")}</div>`
        : `<p class="no-adjustment">Bu ürüne ek fiyat kuralı uygulanmadı.</p>`;
    return `<article class="basket-line">
        <div class="basket-line-main">
            <div class="basket-product-icon" aria-hidden="true">${escapeHtml(line.productName.charAt(0))}</div>
            <div class="basket-product-copy">
                <h3>${escapeHtml(line.productName)}</h3>
                <p>${escapeHtml(line.campaignName)} · ${escapeHtml(line.quantity)} adet</p>
                <span class="unit-price">Kampanyalı birim fiyat ${money(line.unitPrice)}</span>
            </div>
            <div class="basket-line-price">
                ${changed ? `<span class="old-price">${money(line.initialTotal)}</span>` : ""}
                <strong>${money(line.finalTotal)}</strong>
            </div>
        </div>
        ${adjustments}
    </article>`;
}

function renderQuote(quote) {
    content.hidden = false;
    empty.hidden = true;
    revision.textContent = `Revizyon ${quote.pricingRevision}`;
    version.textContent = quote.ruleSetVersionId
        ? `Kural seti #${quote.ruleSetVersionId} ile hesaplandı`
        : "Temel kampanya fiyatlarıyla hesaplandı";
    lines.innerHTML = quote.lines.map(lineMarkup).join("");

    const lineDiscount = Number(quote.lineSubtotal) - Number(quote.initialTotal);
    document.querySelector("#summary-initial").textContent = formatMoney(quote.initialTotal);
    document.querySelector("#summary-line-discount").textContent = discount(lineDiscount);
    document.querySelector("#summary-basket-discount").textContent = discount(quote.basketAdjustmentTotal);
    document.querySelector("#summary-final").textContent = formatMoney(quote.finalTotal);

    basketAdjustments.hidden = quote.basketAdjustments.length === 0;
    basketAdjustmentList.innerHTML = quote.basketAdjustments.map(adjustmentMarkup).join("");
}

async function loadBasket() {
    try {
        const quote = await apiFetch("/basket/quote");
        if (quote) {
            renderQuote(quote);
        } else {
            content.hidden = true;
            empty.hidden = false;
        }
    } catch (error) {
        empty.hidden = true;
        showFeedback(feedback, error.message);
    } finally {
        loading.hidden = true;
    }
}

payButton.addEventListener("click", async () => {
    payButton.disabled = true;
    payButton.textContent = "Ödeme kaydediliyor…";
    try {
        await apiFetch("/basket/pay", {method: "POST"});
        showFeedback(feedback, "Ödemeniz alındı; fiyat kırılımı siparişe kaydedildi.", "success");
        content.hidden = true;
        empty.hidden = false;
    } catch (error) {
        showFeedback(feedback, error.message);
        payButton.disabled = false;
        payButton.textContent = "Güvenli ödemeye geç";
    }
});

loadBasket();
