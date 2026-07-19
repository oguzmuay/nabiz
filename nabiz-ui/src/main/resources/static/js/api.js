export async function apiFetch(url, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = new Headers(options.headers || {});
    headers.set("Accept", "application/json");

    let body = options.body;
    if (body && !(body instanceof FormData) && typeof body !== "string") {
        headers.set("Content-Type", "application/json");
        body = JSON.stringify(body);
    }

    if (!["GET", "HEAD", "OPTIONS"].includes(method)) {
        const csrfToken = document.querySelector('.logout-form input[name="_csrf"]')?.value;
        if (csrfToken) {
            headers.set("X-CSRF-TOKEN", csrfToken);
        }
    }

    const response = await fetch(url, {
        ...options,
        method,
        headers,
        body,
        credentials: "same-origin"
    });

    if (response.redirected && new URL(response.url).pathname === "/login") {
        window.location.assign(response.url);
        throw new Error("Oturum süresi doldu");
    }

    // 204 icin gövde yok ama Spring içerik pazarlıgindan Content-Type: application/json
    // dönebiliyor; bu durumda .json() bos gövdede patlar. Once gövdesizligi ele al.
    const contentType = response.headers.get("content-type") || "";
    const payload = response.status === 204
        ? null
        : contentType.includes("json")
            ? await response.json()
            : await response.text();

    if (!response.ok) {
        const errors = typeof payload === "object" && Array.isArray(payload.errors)
            ? payload.errors.map(error => typeof error === "object" ? error.message : error)
            : [];
        const message = typeof payload === "object"
            ? [payload.message || payload.detail, ...errors].filter(Boolean).join(" · ")
            : payload;
        const requestError = new Error(message || `İstek tamamlanamadı (${response.status})`);
        requestError.payload = payload;
        throw requestError;
    }

    return payload;
}
