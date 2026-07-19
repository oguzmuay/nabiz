import {apiFetch} from "./api.js";
import {escapeHtml, formatDate, formatMoney, showFeedback} from "./ui.js";

const content = document.querySelector("#report-content");
const missing = document.querySelector("#report-missing");
const loading = document.querySelector("#report-loading");
const feedback = document.querySelector("#report-feedback");
const pending = document.querySelector("#report-pending");
const failed = document.querySelector("#report-failed");
const items = document.querySelector("#report-items");
const itemRows = document.querySelector("#report-item-rows");
const regenerateButton = document.querySelector("#regenerate-report");
const reportId = window.location.pathname.split("/").filter(Boolean).at(-1);

function statusClass(status) {
    if (status === "COMPLETED") return "paid";
    if (status === "FAILED") return "cancelled";
    return "reserved";
}

function moneyOrDash(value) {
    return value == null ? "-" : formatMoney(value);
}

function render(detail) {
    const report = detail.report;
    document.querySelector("#report-title").textContent = `Rapor #${report.id}`;
    document.querySelector("#report-date").textContent = report.reportDate;
    document.querySelector("#report-version").textContent = `v${report.version}`;
    const status = document.querySelector("#report-status");
    status.textContent = report.status;
    status.className = `badge ${statusClass(report.status)}`;
    document.querySelector("#report-progress").textContent =
        `${report.processedCount} / ${report.totalCount}`;
    document.querySelector("#report-created-at").textContent = formatDate(report.createdAt);
    document.querySelector("#report-created-by").textContent = report.createdBy;
    regenerateButton.hidden = !detail.regenerable;

    const active = report.status === "PENDING" || report.status === "RUNNING";
    pending.hidden = !active;
    failed.hidden = report.status !== "FAILED";
    items.hidden = report.status !== "COMPLETED";

    if (report.status === "FAILED") {
        failed.textContent = report.failureReason || "Rapor üretimi tamamlanamadı.";
    }
    if (report.status === "COMPLETED") {
        itemRows.innerHTML = detail.items.map(item => `<tr>
            <td><span class="primary-cell">${escapeHtml(item.productName)}</span><br>
                <span class="secondary-text">${escapeHtml(item.productCode)}</span></td>
            <td><span class="badge ${statusClass(item.status === "SUCCESS" ? "COMPLETED" : "FAILED")}">${escapeHtml(item.status)}</span></td>
            <td>${escapeHtml(item.soldQuantity)}</td>
            <td>${escapeHtml(moneyOrDash(item.grossRevenue))}</td>
            <td>${escapeHtml(moneyOrDash(item.totalCost))}</td>
            <td>${escapeHtml(moneyOrDash(item.margin))}</td>
            <td>${escapeHtml(item.errorMessage || "-")}</td>
        </tr>`).join("");
    }
    content.hidden = false;
    loading.hidden = true;
    return active;
}

async function loadReport() {
    try {
        const detail = await apiFetch(`/api/admin/reports/${encodeURIComponent(reportId)}`);
        if (render(detail)) {
            window.setTimeout(loadReport, 1000);
        }
    } catch (error) {
        missing.hidden = false;
        missing.querySelector("p").textContent = error.message;
        loading.hidden = true;
    }
}

regenerateButton.addEventListener("click", async () => {
    regenerateButton.disabled = true;
    try {
        const report = await apiFetch(
            `/api/admin/reports/${encodeURIComponent(reportId)}/regenerate`,
            {method: "POST"}
        );
        window.location.assign(`/admin/reports/${encodeURIComponent(report.id)}?requested=true`);
    } catch (error) {
        showFeedback(feedback, error.message);
        regenerateButton.disabled = false;
    }
});

if (new URLSearchParams(window.location.search).has("requested")) {
    showFeedback(feedback, "Rapor isteği alındı.", "success");
}

loadReport();
