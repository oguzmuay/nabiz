import {apiFetch} from "./api.js";
import {formatDate, showFeedback} from "./ui.js";

const content = document.querySelector("#report-content");
const missing = document.querySelector("#report-missing");
const loading = document.querySelector("#report-loading");
const feedback = document.querySelector("#report-feedback");
const reportId = window.location.pathname.split("/").filter(Boolean).at(-1);

try {
    const report = await apiFetch(`/api/admin/reports/${encodeURIComponent(reportId)}`);
    document.querySelector("#report-title").textContent = `Rapor #${report.id}`;
    document.querySelector("#report-date").textContent = report.reportDate;
    document.querySelector("#report-status").textContent = report.status;
    document.querySelector("#report-created-at").textContent = formatDate(report.createdAt);
    document.querySelector("#report-created-by").textContent = report.createdBy;
    content.hidden = false;
    if (new URLSearchParams(window.location.search).has("created")) {
        showFeedback(feedback, "Rapor başarıyla oluşturuldu.", "success");
    }
} catch (error) {
    missing.hidden = false;
    missing.querySelector("p").textContent = error.message;
} finally {
    loading.hidden = true;
}
