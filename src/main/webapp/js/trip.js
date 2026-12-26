const APP_CONTEXT = (window.APP_CONTEXT || "").replace(/\/$/, "");
const HEARTBEAT_MS = 30000;
const STATUS_POLL_MS = 15000;

let routeContext = null;
let activeTrip = null;
let timerInterval = null;
let heartbeatInterval = null;
let statusInterval = null;
let tripStartedAt = null;

function apiUrl(path) {
    return `${APP_CONTEXT}${path}`;
}

function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value == null ? "" : String(value);
}

function setPanelMessage(message, isError = false) {
    const el = document.getElementById("safe-arrival-message");
    if (!el) return;
    el.textContent = message || "";
    el.classList.toggle("error", Boolean(isError && message));
}

function formatDuration(ms) {
    const totalSeconds = Math.max(0, Math.floor(ms / 1000));
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    if (hours > 0) {
        return `${hours}:${String(minutes).padStart(2, "0")}:${String(seconds).padStart(2, "0")}`;
    }
    return `${String(minutes).padStart(2, "0")}:${String(seconds).padStart(2, "0")}`;
}

function updateTimerDisplay() {
    if (!tripStartedAt) {
        setText("safe-arrival-timer", "00:00");
        return;
    }
    setText("safe-arrival-timer", formatDuration(Date.now() - tripStartedAt));
}

function setTripControlsEnabled(enabled) {
    ["safe-arrival-checkin", "safe-arrival-sos", "safe-arrival-copy"].forEach((id) => {
        const btn = document.getElementById(id);
        if (btn) btn.disabled = !enabled;
    });
}

function isTripOpen(trip) {
    if (!trip) return false;
    const status = String(trip.status || "").toUpperCase();
    return status !== "ARRIVED" && status !== "COMPLETED";
}

function persistTrip() {
    try {
        if (activeTrip) {
            sessionStorage.setItem("safepath.activeTrip", JSON.stringify(activeTrip));
        } else {
            sessionStorage.removeItem("safepath.activeTrip");
        }
    } catch (e) {
        // Ignore storage failures
    }
}

function updateStartButtonState() {
    const startBtn = document.getElementById("safe-arrival-start");
    if (!startBtn) return;
    startBtn.disabled = !routeContext || isTripOpen(activeTrip);
}

function renderTripStatus(trip) {
    if (!trip) {
        setText("safe-arrival-status", "No active trip");
        setText("safe-arrival-eta", "Plan a route to start Safe Arrival.");
        setText("safe-arrival-share", "");
        setTripControlsEnabled(false);
        updateStartButtonState();
        return;
    }

    setText("safe-arrival-status", trip.status || "ACTIVE");
    if (trip.expectedArrivalAt) {
        const eta = new Date(trip.expectedArrivalAt);
        setText(
            "safe-arrival-eta",
            Number.isNaN(eta.getTime())
                ? `Expected arrival: ${trip.expectedArrivalAt}`
                : `Expected arrival: ${eta.toLocaleString()}`
        );
    } else if (routeContext) {
        setText("safe-arrival-eta", `Expected duration: ${routeContext.expectedMinutes} min`);
    }

    const sharePath = trip.sharePath || (trip.shareToken ? `/api/trips/${trip.shareToken}` : "");
    let shareUrl = "";
    if (sharePath) {
        if (sharePath.startsWith("http")) {
            shareUrl = sharePath;
        } else {
            const normalized = sharePath.startsWith("/") ? sharePath : `/${sharePath}`;
            const prefix = APP_CONTEXT && !normalized.startsWith(`${APP_CONTEXT}/`) && normalized !== APP_CONTEXT
                ? APP_CONTEXT
                : "";
            shareUrl = `${window.location.origin}${prefix}${normalized}`;
        }
    }
    const shareEl = document.getElementById("safe-arrival-share");
    if (shareEl) {
        shareEl.textContent = shareUrl;
        shareEl.dataset.shareUrl = shareUrl;
    }
    setTripControlsEnabled(true);
    updateStartButtonState();
}

function getCurrentPosition() {
    return new Promise((resolve, reject) => {
        if (!navigator.geolocation) {
            reject(new Error("Geolocation is not available in this browser."));
            return;
        }
        navigator.geolocation.getCurrentPosition(
            (pos) => resolve({ lat: pos.coords.latitude, lon: pos.coords.longitude }),
            (err) => reject(err),
            { enableHighAccuracy: true, timeout: 10000, maximumAge: 5000 }
        );
    });
}

async function postJson(path, body) {
    const response = await fetch(apiUrl(path), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: body == null ? "{}" : JSON.stringify(body)
    });
    const text = await response.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch (e) {
            data = { error: text };
        }
    }
    if (!response.ok) {
        const message = data && (data.error || data.message) ? (data.error || data.message) : `Request failed (${response.status})`;
        throw new Error(message);
    }
    return data || {};
}

async function refreshTripStatus() {
    if (!activeTrip || !activeTrip.shareToken) return;
    try {
        const response = await fetch(apiUrl(`/api/trips/${encodeURIComponent(activeTrip.shareToken)}`));
        if (!response.ok) return;
        const data = await response.json();
        activeTrip = { ...activeTrip, ...data };
        persistTrip();
        renderTripStatus(activeTrip);
        if (!isTripOpen(activeTrip)) {
            stopTripTimers();
        }
    } catch (error) {
        console.warn("Safe Arrival status refresh failed:", error);
    }
}

async function sendHeartbeat() {
    if (!activeTrip || !activeTrip.tripId) return;
    try {
        const position = await getCurrentPosition();
        await postJson(`/api/trips/${encodeURIComponent(activeTrip.tripId)}/heartbeat`, position);
    } catch (error) {
        console.warn("Safe Arrival heartbeat failed:", error);
    }
}

function startTripTimers() {
    stopTripTimers();
    tripStartedAt = Date.now();
    updateTimerDisplay();
    timerInterval = setInterval(updateTimerDisplay, 1000);
    heartbeatInterval = setInterval(sendHeartbeat, HEARTBEAT_MS);
    statusInterval = setInterval(refreshTripStatus, STATUS_POLL_MS);
    sendHeartbeat();
}

function stopTripTimers() {
    if (timerInterval) clearInterval(timerInterval);
    if (heartbeatInterval) clearInterval(heartbeatInterval);
    if (statusInterval) clearInterval(statusInterval);
    timerInterval = null;
    heartbeatInterval = null;
    statusInterval = null;
}

async function startTrip() {
    if (!routeContext) {
        setPanelMessage("Plan a route before starting Safe Arrival.", true);
        return;
    }

    const contactInput = document.getElementById("safe-arrival-contact");
    const contactLabel = contactInput ? contactInput.value.trim() : "";
    setPanelMessage("Starting trip...");

    try {
        const created = await postJson("/api/trips", {
            originLat: routeContext.originLat,
            originLon: routeContext.originLon,
            destLat: routeContext.destLat,
            destLon: routeContext.destLon,
            expectedMinutes: routeContext.expectedMinutes,
            contactLabel
        });

        activeTrip = created;
        persistTrip();
        renderTripStatus(activeTrip);
        startTripTimers();
        setPanelMessage("Trip started. Share the status link with a trusted contact.");
    } catch (error) {
        setPanelMessage(error.message || "Could not start trip.", true);
    }
}

async function checkIn() {
    if (!activeTrip || !activeTrip.tripId) return;
    setPanelMessage("Sending check-in...");
    try {
        const result = await postJson(`/api/trips/${encodeURIComponent(activeTrip.tripId)}/check-in`);
        activeTrip = { ...activeTrip, ...result };
        persistTrip();
        renderTripStatus(activeTrip);
        setPanelMessage("Check-in recorded.");
        if (!isTripOpen(activeTrip)) {
            stopTripTimers();
        }
    } catch (error) {
        setPanelMessage(error.message || "Check-in failed.", true);
    }
}

async function sendSos() {
    if (!activeTrip || !activeTrip.tripId) return;
    const note = (window.prompt("Optional SOS note for your contact:", "") || "").slice(0, 500);
    setPanelMessage("Sending SOS...");
    try {
        let position = { lat: routeContext ? routeContext.originLat : null, lon: routeContext ? routeContext.originLon : null };
        try {
            position = await getCurrentPosition();
        } catch (e) {
            // Fall back to last known route origin if geolocation is denied
        }
        const result = await postJson(`/api/trips/${encodeURIComponent(activeTrip.tripId)}/sos`, {
            lat: position.lat,
            lon: position.lon,
            note
        });
        activeTrip = { ...activeTrip, ...result };
        persistTrip();
        renderTripStatus(activeTrip);
        setPanelMessage("SOS sent.");
    } catch (error) {
        setPanelMessage(error.message || "SOS failed.", true);
    }
}

async function copyShareLink() {
    const shareEl = document.getElementById("safe-arrival-share");
    const shareUrl = shareEl && shareEl.dataset.shareUrl;
    if (!shareUrl) return;
    try {
        await navigator.clipboard.writeText(shareUrl);
        setPanelMessage("Share link copied.");
    } catch (e) {
        setPanelMessage(shareUrl);
    }
}

export function setSafeArrivalRouteContext(context) {
    routeContext = context;
    if (!activeTrip && context) {
        setText("safe-arrival-eta", `Ready: ${context.expectedMinutes} min via ${context.routeLabel || "selected route"}`);
    }
    updateStartButtonState();
}

let safeArrivalInitialized = false;

export function initSafeArrival() {
    if (safeArrivalInitialized) return;
    safeArrivalInitialized = true;

    const startBtn = document.getElementById("safe-arrival-start");
    const checkinBtn = document.getElementById("safe-arrival-checkin");
    const sosBtn = document.getElementById("safe-arrival-sos");
    const copyBtn = document.getElementById("safe-arrival-copy");

    if (startBtn) startBtn.addEventListener("click", startTrip);
    if (checkinBtn) checkinBtn.addEventListener("click", checkIn);
    if (sosBtn) sosBtn.addEventListener("click", sendSos);
    if (copyBtn) copyBtn.addEventListener("click", copyShareLink);

    try {
        const stored = sessionStorage.getItem("safepath.activeTrip");
        if (stored) {
            activeTrip = JSON.parse(stored);
            renderTripStatus(activeTrip);
            if (isTripOpen(activeTrip)) {
                startTripTimers();
            }
        } else {
            renderTripStatus(null);
        }
    } catch (e) {
        renderTripStatus(null);
    }
}

if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", initSafeArrival);
} else {
    initSafeArrival();
}

console.log("trip.js loaded.");
