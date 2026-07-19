const moneyFormatter = new Intl.NumberFormat("tr-TR", {
    style: "currency",
    currency: "TRY",
    minimumFractionDigits: 2
});

const dateFormatter = new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short"
});

export function formatMoney(value) {
    return moneyFormatter.format(Number(value));
}

export function formatDate(value) {
    return value ? dateFormatter.format(new Date(value)) : "-";
}

export function escapeHtml(value) {
    const node = document.createElement("span");
    node.textContent = value == null ? "" : String(value);
    return node.innerHTML;
}

export function showFeedback(element, message, kind = "error") {
    element.textContent = message;
    element.className = kind === "success" ? "notice notice-success" : "form-alert";
    element.hidden = false;
}

export function hideFeedback(element) {
    element.hidden = true;
}
