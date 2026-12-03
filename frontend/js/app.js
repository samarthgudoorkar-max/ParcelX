"use strict";
const THEME_STORAGE_KEY = "parcelx-theme";
const VIEW_TITLES = {
    overview: "Operations Overview",
    register: "Register Incoming Parcel",
    track: "Track & Manage Parcel",
    all: "All Registered Parcels",
    pending: "Pending Deliveries",
    about: "Settings & About"
};
let pendingConfirmationAction = null;
function byId(id) {
    const el = document.getElementById(id);
    if (!el)
        throw new Error(`Missing DOM element #${id}`);
    return el;
}
function escapeHtml(raw) {
    const s = raw ?? "";
    return s
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}
function statusBadgeHtml(status) {
    const map = {
        "Received": "badge-received",
        "Out for Delivery": "badge-out",
        "Delivered": "badge-delivered",
        "Returned": "badge-returned"
    };
    return `<span class="badge ${map[status] ?? "badge-received"}">${escapeHtml(status)}</span>`;
}
function renderTimelineHtml(history) {
    return history.map((ev) => `
    <li class="timeline-item">
      <div class="timeline-time">${escapeHtml(ev.eventTimestampFormatted)}</div>
      <div class="timeline-title">${ev.previousStatus ? `${escapeHtml(ev.previousStatus)} &rarr; ` : ""}${escapeHtml(ev.newStatus)}</div>
      <div class="timeline-remarks">${escapeHtml(ev.remarks)}</div>
    </li>`).join("");
}
async function apiRequest(url, options) {
    const response = await fetch(url, {
        headers: { "Content-Type": "application/json" },
        ...options
    });
    const data = await response.json();
    if (!response.ok) {
        throw new Error(data?.message || `Request failed (${response.status})`);
    }
    return data;
}
function getCurrentTheme() {
    const attr = document.documentElement.getAttribute("data-theme");
    return attr === "light" ? "light" : "dark";
}
function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem(THEME_STORAGE_KEY, theme);
    const isLight = theme === "light";
    document.querySelectorAll(".js-theme-toggle").forEach((toggle) => {
        toggle.setAttribute("aria-pressed", String(isLight));
        toggle.setAttribute("aria-label", isLight ? "Switch to dark mode" : "Switch to light mode");
        const icon = toggle.querySelector(".theme-icon");
        const label = toggle.querySelector(".theme-label");
        if (icon)
            icon.textContent = isLight ? "\u263E" : "\u2600";
        if (label)
            label.textContent = isLight ? "Dark Mode" : "Light Mode";
    });
}
function initThemeToggle() {
    const saved = localStorage.getItem(THEME_STORAGE_KEY);
    applyTheme(saved === "light" ? "light" : "dark");
    document.querySelectorAll(".js-theme-toggle").forEach((toggle) => {
        toggle.addEventListener("click", () => {
            const next = getCurrentTheme() === "dark" ? "light" : "dark";
            applyTheme(next);
        });
    });
}
function applyRouteMode(path, pushState) {
    const isAdmin = path === "/admin" || path === "/admin/" || path === "/admin.html";
    document.documentElement.classList.toggle("route-admin", isAdmin);
    if (pushState) {
        window.history.pushState({}, "", isAdmin ? "/admin" : "/");
    }
    if (isAdmin) {
        void loadOverview();
    }
    else {
        window.scrollTo({ top: 0, behavior: "smooth" });
    }
}
function initUnifiedRouting() {
    document.querySelectorAll("[data-app-route]").forEach((link) => {
        link.addEventListener("click", (e) => {
            e.preventDefault();
            applyRouteMode(link.dataset.appRoute || "/", true);
        });
    });
    window.addEventListener("popstate", () => {
        applyRouteMode(window.location.pathname, false);
    });
}
async function searchStudentParcel(rawId) {
    const cleanId = rawId.trim();
    const feedback = byId("student-track-feedback");
    const resultCard = byId("student-track-result");
    const notFoundCard = byId("student-not-found");
    feedback.className = "alert-banner hidden";
    if (!cleanId) {
        resultCard.classList.add("hidden");
        notFoundCard.classList.add("hidden");
        feedback.textContent = "Please enter a parcel tracking ID (e.g. 26951A0001).";
        feedback.className = "alert-banner alert-error";
        return;
    }
    try {
        const data = await apiRequest(`/api/parcels/${encodeURIComponent(cleanId)}`);
        const p = data.parcel;
        byId("student-res-id").textContent = p.trackingId;
        byId("student-res-badge").innerHTML = statusBadgeHtml(p.status);
        byId("student-res-sender").textContent = p.sender;
        byId("student-res-recipient").textContent = p.recipient;
        byId("student-res-dept").textContent = p.department || "Main Campus Mailroom";
        byId("student-res-desc").textContent = p.description || "Standard campus parcel";
        byId("student-res-created").textContent = p.createdAtFormatted;
        byId("student-res-updated").textContent = p.updatedAtFormatted;
        byId("student-tracking-timeline").innerHTML = renderTimelineHtml(data.history);
        notFoundCard.classList.add("hidden");
        resultCard.classList.remove("hidden");
        resultCard.scrollIntoView({ behavior: "smooth", block: "nearest" });
    }
    catch (err) {
        resultCard.classList.add("hidden");
        byId("student-not-found-msg").textContent = err.message;
        notFoundCard.classList.remove("hidden");
        notFoundCard.scrollIntoView({ behavior: "smooth", block: "nearest" });
    }
}
function initStudentPortal() {
    const form = byId("student-track-form");
    const input = byId("student-track-input");
    form.addEventListener("submit", (e) => {
        e.preventDefault();
        void searchStudentParcel(input.value);
    });
    document.querySelectorAll("[data-sample-id]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const sampleId = btn.dataset.sampleId || "";
            input.value = sampleId;
            void searchStudentParcel(sampleId);
        });
    });
    const navTrack = document.getElementById("nav-track-link");
    if (navTrack) {
        navTrack.addEventListener("click", () => {
            setTimeout(() => input.focus(), 100);
        });
    }
    const queryId = new URLSearchParams(window.location.search).get("id");
    if (queryId) {
        input.value = queryId;
        void searchStudentParcel(queryId);
    }
    else if (window.location.pathname.startsWith("/track")) {
        input.focus();
    }
}
function showAdminAlert(message, kind) {
    const banner = byId("alert-banner");
    banner.textContent = message;
    banner.className = `alert-banner ${kind === "success" ? "alert-success" : "alert-error"}`;
}
function clearAdminAlert() {
    const banner = byId("alert-banner");
    banner.className = "alert-banner hidden";
    banner.textContent = "";
}
function switchAdminView(view) {
    document.querySelectorAll(".view-section").forEach((el) => el.classList.remove("active"));
    document.querySelectorAll(".nav-item").forEach((el) => el.classList.remove("active"));
    byId(`view-${view}`).classList.add("active");
    const navBtn = document.querySelector(`.nav-item[data-view="${view}"]`);
    if (navBtn)
        navBtn.classList.add("active");
    byId("page-title").textContent = VIEW_TITLES[view];
    byId("sidebar").classList.remove("open");
    if (view === "overview")
        void loadOverview();
    if (view === "all")
        void loadAllParcels();
    if (view === "pending")
        void loadPendingParcels();
}
async function loadOverview() {
    try {
        const [dash, pendingRes] = await Promise.all([
            apiRequest("/api/dashboard"),
            apiRequest("/api/parcels/pending")
        ]);
        byId("kpi-total").textContent = String(dash.summary.total);
        byId("kpi-received").textContent = String(dash.summary.received);
        byId("kpi-out").textContent = String(dash.summary.outForDelivery);
        byId("kpi-delivered").textContent = String(dash.summary.delivered);
        byId("kpi-returned").textContent = String(dash.summary.returned);
        byId("current-date").textContent = dash.serverDate;
        const recentBody = byId("recent-parcels-body");
        recentBody.innerHTML = dash.recentParcels.length === 0
            ? `<tr><td colspan="6" class="empty-state">No parcels registered yet.</td></tr>`
            : dash.recentParcels.map((p) => `
          <tr>
            <td><button class="tracking-link" data-track="${escapeHtml(p.trackingId)}">${escapeHtml(p.trackingId)}</button></td>
            <td>${escapeHtml(p.sender)}</td>
            <td>${escapeHtml(p.recipient)}</td>
            <td>${statusBadgeHtml(p.status)}</td>
            <td>${escapeHtml(p.createdAtFormatted)}</td>
            <td><button class="btn btn-ghost btn-sm" data-track="${escapeHtml(p.trackingId)}">Inspect</button></td>
          </tr>`).join("");
        const miniPending = byId("overview-pending-list");
        const topPending = pendingRes.parcels.slice(0, 4);
        miniPending.innerHTML = topPending.length === 0
            ? `<p class="muted-copy">No parcels awaiting delivery.</p>`
            : topPending.map((p) => `
          <div class="mini-item">
            <div>
              <button class="tracking-link" data-track="${escapeHtml(p.trackingId)}">${escapeHtml(p.trackingId)}</button>
              <div class="muted-copy">${escapeHtml(p.recipient)}</div>
            </div>
            ${statusBadgeHtml(p.status)}
          </div>`).join("");
    }
    catch (err) {
        showAdminAlert(err.message, "error");
    }
}
async function submitRegistration(sender, recipient, department, description, showReceipt) {
    clearAdminAlert();
    if (!sender.trim() || !recipient.trim()) {
        showAdminAlert("Sender and recipient names are required.", "error");
        return;
    }
    try {
        const res = await apiRequest("/api/parcels", {
            method: "POST",
            body: JSON.stringify({ sender, recipient, department, description })
        });
        showAdminAlert(res.message || `Parcel ${res.parcel.trackingId} registered.`, "success");
        if (showReceipt) {
            byId("register-receipt-body").innerHTML = `
        <div class="detail-grid">
          <div class="detail-item"><span>Tracking ID</span><strong class="text-cyan">${escapeHtml(res.parcel.trackingId)}</strong></div>
          <div class="detail-item"><span>Initial Status</span><div>${statusBadgeHtml(res.parcel.status)}</div></div>
          <div class="detail-item"><span>Sender</span><strong>${escapeHtml(res.parcel.sender)}</strong></div>
          <div class="detail-item"><span>Recipient</span><strong>${escapeHtml(res.parcel.recipient)}</strong></div>
          <div class="detail-item"><span>Registered At</span><strong>${escapeHtml(res.parcel.createdAtFormatted)}</strong></div>
          <div class="detail-item"><span>Department</span><strong>${escapeHtml(res.parcel.department || "—")}</strong></div>
        </div>
        <div class="form-actions" style="margin-top:14px;">
          <button type="button" class="btn btn-cyan" data-track="${escapeHtml(res.parcel.trackingId)}">Open Tracking Timeline</button>
        </div>`;
        }
        await loadOverview();
    }
    catch (err) {
        showAdminAlert(err.message, "error");
    }
}
async function lookupAndRenderAdminParcel(trackingId) {
    const cleanId = trackingId.trim();
    if (!cleanId) {
        showAdminAlert("Enter a tracking ID to search.", "error");
        return;
    }
    clearAdminAlert();
    switchAdminView("track");
    byId("track-search-input").value = cleanId;
    const container = byId("track-result-container");
    const emptyState = byId("track-empty-state");
    try {
        const data = await apiRequest(`/api/parcels/${encodeURIComponent(cleanId)}`);
        renderTrackedAdminParcel(data);
        container.classList.remove("hidden");
        emptyState.classList.add("hidden");
    }
    catch (err) {
        container.classList.add("hidden");
        emptyState.classList.remove("hidden");
        emptyState.textContent = err.message;
        showAdminAlert(err.message, "error");
    }
}
function renderTrackedAdminParcel(data) {
    const p = data.parcel;
    byId("track-summary-card").innerHTML = `
    <div class="card-header">
      <h2>Parcel Details</h2>
      ${statusBadgeHtml(p.status)}
    </div>
    <div class="detail-grid">
      <div class="detail-item"><span>Tracking ID</span><strong class="text-cyan">${escapeHtml(p.trackingId)}</strong></div>
      <div class="detail-item"><span>Registered</span><strong>${escapeHtml(p.createdAtFormatted)}</strong></div>
      <div class="detail-item"><span>Sender</span><strong>${escapeHtml(p.sender)}</strong></div>
      <div class="detail-item"><span>Recipient</span><strong>${escapeHtml(p.recipient)}</strong></div>
      <div class="detail-item"><span>Department / Room</span><strong>${escapeHtml(p.department || "—")}</strong></div>
      <div class="detail-item"><span>Last Updated</span><strong>${escapeHtml(p.updatedAtFormatted)}</strong></div>
    </div>
    <div class="detail-item"><span>Description</span><strong>${escapeHtml(p.description || "No description provided.")}</strong></div>`;
    const updateCard = byId("status-update-card");
    if (p.terminal || p.allowedNextStatuses.length === 0) {
        updateCard.innerHTML = `
      <div class="card-header"><h2>Status Management</h2></div>
      <p class="muted-copy">This parcel is in a terminal state (${escapeHtml(p.status)}) and cannot be transitioned further.</p>`;
    }
    else {
        const options = p.allowedNextStatuses
            .map((s) => `<option value="${escapeHtml(s)}">${escapeHtml(s)}</option>`).join("");
        updateCard.innerHTML = `
      <div class="card-header"><h2>Update Parcel Status</h2></div>
      <form id="status-update-form" class="stack-form">
        <label>Next Status<select id="next-status-select">${options}</select></label>
        <label>Remarks (Optional)<input id="status-remarks-input" type="text" maxlength="200" placeholder="e.g. Handed over to hostel courier" /></label>
        <button type="submit" class="btn btn-gold">Update Status</button>
      </form>`;
        byId("status-update-form").addEventListener("submit", (e) => {
            e.preventDefault();
            const nextStatus = byId("next-status-select").value;
            const remarks = byId("status-remarks-input").value;
            requestStatusConfirmation(p.trackingId, p.status, nextStatus, remarks);
        });
    }
    byId("tracking-timeline").innerHTML = renderTimelineHtml(data.history);
}
function requestStatusConfirmation(trackingId, currentStatus, nextStatus, remarks) {
    byId("confirm-message").textContent =
        `Confirm changing parcel ${trackingId} from "${currentStatus}" to "${nextStatus}"? This action will be recorded in tracking history.`;
    pendingConfirmationAction = async () => {
        const updated = await apiRequest(`/api/parcels/${encodeURIComponent(trackingId)}/status`, { method: "PUT", body: JSON.stringify({ status: nextStatus, remarks }) });
        showAdminAlert(updated.message || "Status updated.", "success");
        if (byId("view-track").classList.contains("active"))
            renderTrackedAdminParcel(updated);
        if (byId("view-pending").classList.contains("active"))
            await loadPendingParcels();
        if (byId("view-all").classList.contains("active"))
            await loadAllParcels();
        await loadOverview();
    };
    byId("confirm-modal").classList.remove("hidden");
}
async function loadAllParcels() {
    const status = byId("all-status-filter").value;
    const q = byId("all-search-input").value;
    const params = new URLSearchParams();
    if (status && status !== "ALL")
        params.set("status", status);
    if (q.trim())
        params.set("q", q.trim());
    try {
        const res = await apiRequest(`/api/parcels?${params.toString()}`);
        const tbody = byId("all-parcels-body");
        tbody.innerHTML = res.parcels.length === 0
            ? `<tr><td colspan="7" class="empty-state">No matching parcels found.</td></tr>`
            : res.parcels.map((p) => `
          <tr>
            <td><button class="tracking-link" data-track="${escapeHtml(p.trackingId)}">${escapeHtml(p.trackingId)}</button></td>
            <td>${escapeHtml(p.sender)}</td>
            <td>${escapeHtml(p.recipient)}</td>
            <td>${escapeHtml(p.department || "—")}</td>
            <td>${statusBadgeHtml(p.status)}</td>
            <td>${escapeHtml(p.createdAtFormatted)}</td>
            <td><button class="btn btn-cyan btn-sm" data-track="${escapeHtml(p.trackingId)}">Track / Update</button></td>
          </tr>`).join("");
    }
    catch (err) {
        showAdminAlert(err.message, "error");
    }
}
async function loadPendingParcels() {
    try {
        const res = await apiRequest("/api/parcels/pending");
        byId("pending-count-pill").textContent = `${res.count} Pending`;
        const tbody = byId("pending-parcels-body");
        tbody.innerHTML = res.parcels.length === 0
            ? `<tr><td colspan="7" class="empty-state">All registered parcels have been delivered or returned.</td></tr>`
            : res.parcels.map((p) => {
                const nextPrimary = p.allowedNextStatuses[0] || "";
                return `
            <tr>
              <td><button class="tracking-link" data-track="${escapeHtml(p.trackingId)}">${escapeHtml(p.trackingId)}</button></td>
              <td>${escapeHtml(p.sender)}</td>
              <td>${escapeHtml(p.recipient)}</td>
              <td>${escapeHtml(p.department || "—")}</td>
              <td>${statusBadgeHtml(p.status)}</td>
              <td>${escapeHtml(p.createdAtFormatted)}</td>
              <td class="form-actions">
                ${nextPrimary ? `<button class="btn btn-gold btn-sm" data-advance="${escapeHtml(p.trackingId)}" data-current="${escapeHtml(p.status)}" data-next="${escapeHtml(nextPrimary)}">Mark ${escapeHtml(nextPrimary)}</button>` : ""}
                <button class="btn btn-ghost btn-sm" data-track="${escapeHtml(p.trackingId)}">Details</button>
              </td>
            </tr>`;
            }).join("");
    }
    catch (err) {
        showAdminAlert(err.message, "error");
    }
}
function initAdminDashboard() {
    document.querySelectorAll(".nav-item[data-view]").forEach((btn) => {
        btn.addEventListener("click", () => switchAdminView(btn.dataset.view));
    });
    document.querySelectorAll("[data-nav]").forEach((btn) => {
        btn.addEventListener("click", () => switchAdminView(btn.dataset.nav));
    });
    byId("menu-toggle").addEventListener("click", () => byId("sidebar").classList.toggle("open"));
    byId("topbar-search-form").addEventListener("submit", (e) => {
        e.preventDefault();
        void lookupAndRenderAdminParcel(byId("topbar-search-input").value);
    });
    byId("overview-track-form").addEventListener("submit", (e) => {
        e.preventDefault();
        void lookupAndRenderAdminParcel(byId("overview-track-input").value);
    });
    byId("track-search-form").addEventListener("submit", (e) => {
        e.preventDefault();
        void lookupAndRenderAdminParcel(byId("track-search-input").value);
    });
    byId("quick-register-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const form = e.currentTarget;
        await submitRegistration(byId("quick-sender").value, byId("quick-recipient").value, byId("quick-dept").value, byId("quick-desc").value, false);
        form.reset();
    });
    byId("register-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const form = e.currentTarget;
        await submitRegistration(byId("reg-sender").value, byId("reg-recipient").value, byId("reg-dept").value, byId("reg-desc").value, true);
        form.reset();
    });
    byId("all-status-filter").addEventListener("change", () => void loadAllParcels());
    byId("all-search-input").addEventListener("input", () => void loadAllParcels());
    byId("seed-demo-btn").addEventListener("click", async () => {
        try {
            const res = await apiRequest("/api/demo/seed", { method: "POST" });
            showAdminAlert(res.message, "success");
            await loadOverview();
        }
        catch (err) {
            showAdminAlert(err.message, "error");
        }
    });
    byId("confirm-cancel-btn").addEventListener("click", () => {
        pendingConfirmationAction = null;
        byId("confirm-modal").classList.add("hidden");
    });
    byId("confirm-accept-btn").addEventListener("click", async () => {
        const action = pendingConfirmationAction;
        pendingConfirmationAction = null;
        byId("confirm-modal").classList.add("hidden");
        if (!action)
            return;
        try {
            await action();
        }
        catch (err) {
            showAdminAlert(err.message, "error");
        }
    });
    document.addEventListener("click", (e) => {
        const target = e.target;
        const trackBtn = target.closest("[data-track]");
        if (trackBtn?.dataset.track) {
            void lookupAndRenderAdminParcel(trackBtn.dataset.track);
            return;
        }
        const advBtn = target.closest("[data-advance]");
        if (advBtn?.dataset.advance && advBtn.dataset.next && advBtn.dataset.current) {
            requestStatusConfirmation(advBtn.dataset.advance, advBtn.dataset.current, advBtn.dataset.next, "");
        }
    });
    void loadOverview();
}
document.addEventListener("DOMContentLoaded", () => {
    initThemeToggle();
    initUnifiedRouting();
    if (document.getElementById("student-track-form")) {
        initStudentPortal();
    }
    if (document.getElementById("view-overview")) {
        initAdminDashboard();
    }
});
