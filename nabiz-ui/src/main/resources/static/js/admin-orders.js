import {apiFetch} from "./api.js";
import {escapeHtml, formatDate, formatMoney, showFeedback} from "./ui.js";

const list = document.querySelector("#order-list");
const empty = document.querySelector("#order-empty");
const loading = document.querySelector("#order-loading");
const feedback = document.querySelector("#order-feedback");

function renderOrder(order) {
    const statusClass = order.status === "PAID" ? "paid" : order.status === "RESERVED" ? "reserved" : "cancelled";
    const items = order.items.map(item => `<tr>
        <td class="primary-cell">${escapeHtml(item.productName)}</td>
        <td class="secondary-text">${escapeHtml(item.campaignName)}</td>
        <td class="numeric">${escapeHtml(item.quantity)}</td>
        <td class="numeric">${escapeHtml(formatMoney(item.unitPrice))}</td>
        <td class="price numeric text-right">${escapeHtml(formatMoney(item.lineTotal))}</td>
    </tr>`).join("");
    return `<article class="card order-card">
        <div class="order-summary">
            <div><span class="meta-label">Sipariş numarası</span><span class="meta-value">#${escapeHtml(order.orderId)}</span></div>
            <div><span class="meta-label">Kullanıcı</span><span class="meta-value">${escapeHtml(order.userName)}</span></div>
            <div><span class="meta-label">Durum</span><span class="badge ${statusClass}">${escapeHtml(order.status)}</span></div>
            <div class="order-total"><span class="meta-label">Toplam</span><span class="meta-value numeric">${escapeHtml(formatMoney(order.total))}</span></div>
        </div>
        <div class="card-header"><div><h2 class="card-title">Sipariş kalemleri</h2>
            <p class="card-subtitle">Oluşturulma: ${escapeHtml(formatDate(order.createdAt))}</p></div></div>
        <div class="table-wrap"><table class="data-table"><thead><tr><th>Ürün</th><th>Kampanya</th>
            <th>Adet</th><th>Birim fiyat</th><th class="text-right">Satır tutarı</th></tr></thead>
            <tbody>${items}</tbody></table></div>
    </article>`;
}

try {
    const orders = await apiFetch("/api/admin/orders");
    empty.hidden = orders.length > 0;
    list.innerHTML = orders.map(renderOrder).join("");
} catch (error) {
    showFeedback(feedback, error.message);
} finally {
    loading.hidden = true;
}
