import {apiFetch} from "./api.js";
import {escapeHtml, formatDate, showFeedback} from "./ui.js";

const table = document.querySelector("#report-table");
const body = document.querySelector("#report-rows");
const empty = document.querySelector("#report-empty");
const loading = document.querySelector("#report-loading");
const feedback = document.querySelector("#report-feedback");
const createButton = document.querySelector("#create-report");

function statusClass(status) {
    if (status === "COMPLETED") return "paid";
    if (status === "FAILED") return "cancelled";
    return "reserved";
}

async function loadReports() {
    try {
        const reports = await apiFetch("/api/admin/reports");
        table.hidden = reports.length === 0;
        empty.hidden = reports.length > 0;
        body.innerHTML = reports.map(report => `<tr>
            <td class="primary-cell">#${escapeHtml(report.id)}</td>
            <td>${escapeHtml(report.reportDate)}</td>
            <td>v${escapeHtml(report.version)}</td>
            <td><span class="badge ${statusClass(report.status)}">${escapeHtml(report.status)}</span></td>
            <td>${escapeHtml(report.processedCount)} / ${escapeHtml(report.totalCount)}</td>
            <td class="secondary-text">${escapeHtml(formatDate(report.createdAt))}</td>
            <td>${escapeHtml(report.createdBy)}</td>
            <td class="text-right"><a class="btn btn-secondary btn-sm" href="/admin/reports/${encodeURIComponent(report.id)}">İncele</a></td>
        </tr>`).join("");
    } catch (error) {
        showFeedback(feedback, error.message);
    } finally {
        loading.hidden = true;
    }
}

createButton.addEventListener("click", async () => {
    createButton.disabled = true;
    try {
        const report = await apiFetch("/api/admin/reports", {method: "POST"});
        window.location.assign(`/admin/reports/${encodeURIComponent(report.id)}?requested=true`);
    } catch (error) {
        showFeedback(feedback, error.message);
        createButton.disabled = false;
    }
});

loadReports();
