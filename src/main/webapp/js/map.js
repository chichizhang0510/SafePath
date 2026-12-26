import { loadCrimeByRange, renderCrimeList, addCrimeMarkers, getAllCachedCrimes, initFilters, showLoadingIndicator, hideLoadingIndicator, escapeHtml } from "./crime.js";
import { initSafeArrival, setSafeArrivalRouteContext } from "./trip.js";

let map;
let directionsService;

let routePolylines = [];   // Route polylines
let routeStrokeColors = []; // Original risk colors for hover reset
let markers = [];          // Start and end point markers
let selectedRouteIndex = null;

let lastScoredRoutes = [];
let lastRecommendations = null;
let currentRouteMode = "safest";
let crimeRefreshTimer = null;
let crimeRefreshInFlight = false;
let crimeRefreshQueued = false;

const UNKNOWN_ROUTE_COLOR = "#9aa0a6";

// ===================================================
// Initialize Map
// ===================================================
function initMap() {
    const center = { lat: 47.6062, lng: -122.3321 };

    console.log("🗺️ Creating map instance...");
    map = new google.maps.Map(document.getElementById("map"), {
        zoom: 14,
        center,
    });
    
    console.log("🗺️ Map created:", map);
    console.log("🗺️ Map instanceof google.maps.Map?", map instanceof google.maps.Map);
    
    // Mount map to window for use by other modules
    window.map = map;
    
    console.log("🗺️ window.map assigned:", window.map);
    console.log("🗺️ window.map instanceof google.maps.Map?", window.map instanceof google.maps.Map);

    directionsService = new google.maps.DirectionsService();

    initAutocomplete();
    initRouteModeTabs();
    initSafeArrival();

    // Initialize filters
    // loadCrimeTypes(); // Load crime type options - removed
    initFilters(); // Set up filter event listeners

    // Load crime data after map is initially loaded
    google.maps.event.addListenerOnce(map, "idle", () => {
        scheduleCrimeRefresh();
    });

    // Auto-load data when user drags or zooms the map
    map.addListener("idle", scheduleCrimeRefresh);

    // Listen for window resize
    window.addEventListener('resize', () => {
        if (map) google.maps.event.trigger(map, 'resize');
    });

    const mapElement = document.getElementById("map");
    if (mapElement && window.ResizeObserver) {
        const resizeObserver = new ResizeObserver(() => {
            if (map) google.maps.event.trigger(map, 'resize');
        });
        resizeObserver.observe(mapElement);
    }
}

function scheduleCrimeRefresh() {
    clearTimeout(crimeRefreshTimer);
    crimeRefreshTimer = setTimeout(() => {
        refreshCrimeByMapBounds();
    }, 300);
}


// ===================================================
// Auto-load crime data based on map bounds
// ===================================================
async function refreshCrimeByMapBounds() {
    console.log("📍 refreshCrimeByMapBounds called");
    console.log("📍 map exists?", !!map);
    console.log("📍 window.map exists?", !!window.map);
    console.log("📍 map instanceof google.maps.Map?", map instanceof google.maps.Map);
    
    if (!map) {
        console.error("❌ map is not available in refreshCrimeByMapBounds");
        return;
    }

    if (crimeRefreshInFlight) {
        crimeRefreshQueued = true;
        return;
    }

    const bounds = map.getBounds();
    if (!bounds) {
        console.warn("⚠️ map.getBounds() returned null/undefined");
        return;
    }

    const ne = bounds.getNorthEast();
    const sw = bounds.getSouthWest();

    const minLat = sw.lat();
    const maxLat = ne.lat();
    const minLon = sw.lng();
    const maxLon = ne.lng();

    console.log("📍 地图范围：", { minLat, maxLat, minLon, maxLon });

    crimeRefreshInFlight = true;
    // Show loading indicator
    showLoadingIndicator();

    try {
        // Call crime.js API, default 180 days (half year)
        const result = await loadCrimeByRange(minLat, maxLat, minLon, maxLon);
        const crimes = Array.isArray(result) ? result : (result && Array.isArray(result.crimes) ? result.crimes : []);
        const total = result && typeof result.total === "number" ? result.total : crimes.length;

        console.log("📍 Loaded crime data count:", crimes.length, " / Total:", total);

        // Render list and markers (non-append mode)
        renderCrimeList(crimes, false, total);
        addCrimeMarkers(getAllCachedCrimes(), false);

        if (crimes.length > 0) {
            console.log("✅ Successfully added", crimes.length, "marker points on map");
        } else {
            console.warn("⚠️ No crime data in current map bounds");
        }
    } catch (error) {
        console.error("❌ Failed to refresh crime data:", error);
    } finally {
        // Hide loading indicator
        hideLoadingIndicator();
        crimeRefreshInFlight = false;
        if (crimeRefreshQueued) {
            crimeRefreshQueued = false;
            scheduleCrimeRefresh();
        }
    }
}


// ===================================================
// Remaining route planning code (keep as is)
// ===================================================
function initAutocomplete() {
    const inputFrom = document.getElementById("location-input");
    const inputTo = document.querySelector(".search-destination");

    const acFrom = new google.maps.places.Autocomplete(inputFrom);
    const acTo = new google.maps.places.Autocomplete(inputTo);

    acFrom.addListener("place_changed", () => {
        const place = acFrom.getPlace();
        if (!place || !place.geometry) return;

        map.setCenter(place.geometry.location);
        map.setZoom(15);

        addMarker(place.geometry.location);
    });

    acTo.addListener("place_changed", () => {
        calculateRoute();
    });
}

function initRouteModeTabs() {
    const tabs = document.getElementById("route-mode-tabs");
    if (!tabs) return;

    tabs.querySelectorAll("[data-mode]").forEach((button) => {
        button.addEventListener("click", () => {
            const mode = button.getAttribute("data-mode");
            if (!mode || mode === currentRouteMode) return;
            currentRouteMode = mode;
            updateRouteModeTabState();
            if (lastScoredRoutes.length > 0) {
                renderRankedRoutes();
            }
        });
    });
    updateRouteModeTabState();
}

function updateRouteModeTabState() {
    const tabs = document.getElementById("route-mode-tabs");
    if (!tabs) return;
    tabs.querySelectorAll("[data-mode]").forEach((button) => {
        const active = button.getAttribute("data-mode") === currentRouteMode;
        button.classList.toggle("active", active);
        button.setAttribute("aria-selected", active ? "true" : "false");
    });
}

function showRouteModeTabs(visible) {
    const tabs = document.getElementById("route-mode-tabs");
    if (!tabs) return;
    tabs.hidden = !visible;
}


// ---------- Utilities ----------
function addMarker(position) {
    const m = new google.maps.Marker({
        map,
        position
    });
    markers.push(m);
}

function clearMapObjects() {
    routePolylines.forEach(p => p.setMap(null));
    routePolylines = [];
    routeStrokeColors = [];

    markers.forEach(m => m.setMap(null));
    markers = [];
}

function toNumber(value) {
    const n = Number(value);
    return Number.isFinite(n) ? n : null;
}

function sanitizeGoogleInstruction(html) {
    const escaped = escapeHtml(html || "");
    return escaped
        .replace(/&lt;b&gt;/gi, "<b>")
        .replace(/&lt;\/b&gt;/gi, "</b>")
        .replace(/&lt;div&gt;/gi, "<div>")
        .replace(/&lt;\/div&gt;/gi, "</div>");
}

function isInsufficientData(riskInfo) {
    if (!riskInfo) return true;
    if (riskInfo.dataStatus === "INSUFFICIENT_DATA") return true;
    const coverage = toNumber(riskInfo.coverage);
    if (coverage != null && coverage < 0.30) return true;
    return false;
}

function getRouteRiskPresentation(riskInfo) {
    if (isInsufficientData(riskInfo)) {
        return {
            level: "unknown",
            label: riskInfo ? "Insufficient data" : "Unknown",
            css: "unknown",
            blockClass: "risk-unknown",
            color: UNKNOWN_ROUTE_COLOR
        };
    }

    const safetyScore = toNumber(riskInfo.safetyScore);
    if (safetyScore != null) {
        if (safetyScore >= 80) {
            return { level: "safe", label: "Safe", css: "safe", blockClass: "risk-very-low", color: "#84fab0" };
        }
        if (safetyScore >= 60) {
            return { level: "low", label: "Low Risk", css: "low", blockClass: "risk-low", color: "#667eea" };
        }
        if (safetyScore >= 40) {
            return { level: "medium", label: "Medium Risk", css: "medium", blockClass: "risk-medium", color: "#764ba2" };
        }
        return { level: "high", label: "High Risk", css: "high", blockClass: "risk-high", color: "#f5576c" };
    }

    const riskScore = toNumber(riskInfo.totalRiskScore);
    if (riskScore == null) {
        return {
            level: "unknown",
            label: "Unknown",
            css: "unknown",
            blockClass: "risk-unknown",
            color: UNKNOWN_ROUTE_COLOR
        };
    }

    if (riskScore >= 0.7) {
        return { level: "high", label: "High Risk", css: "high", blockClass: "risk-high", color: "#f5576c" };
    }
    if (riskScore >= 0.4) {
        return { level: "medium", label: "Medium Risk", css: "medium", blockClass: "risk-medium", color: "#764ba2" };
    }
    if (riskScore >= 0.2) {
        return { level: "low", label: "Low Risk", css: "low", blockClass: "risk-low", color: "#667eea" };
    }
    return { level: "safe", label: "Safe", css: "safe", blockClass: "risk-very-low", color: "#84fab0" };
}

function getStepRisks(riskInfo) {
    if (!riskInfo) return [];
    if (Array.isArray(riskInfo.stepRisks)) return riskInfo.stepRisks;
    return [];
}

function getStepAverageRisk(stepRisk) {
    if (!stepRisk) return null;
    return toNumber(stepRisk.averageRiskScore);
}

function isHighRiskStep(stepRisk) {
    if (!stepRisk) return false;
    if (String(stepRisk.dominantRiskLabel || "").toUpperCase() === "HIGH") return true;
    const score = getStepAverageRisk(stepRisk);
    return score != null && score >= 0.5;
}

function isMediumRiskStep(stepRisk) {
    if (!stepRisk) return false;
    if (String(stepRisk.dominantRiskLabel || "").toUpperCase() === "MEDIUM") return true;
    const score = getStepAverageRisk(stepRisk);
    return score != null && score >= 0.3;
}

function getRouteDurationSeconds(routeData) {
    const fromApi = routeData.riskInfo && toNumber(routeData.riskInfo.durationSeconds);
    if (fromApi != null) return fromApi;
    const duration = routeData.route && routeData.route.legs && routeData.route.legs[0] && routeData.route.legs[0].duration;
    return duration && duration.value != null ? duration.value : Number.POSITIVE_INFINITY;
}

function getSafetyRankValue(routeData) {
    if (isInsufficientData(routeData.riskInfo)) return Number.POSITIVE_INFINITY;
    const safetyScore = routeData.riskInfo && toNumber(routeData.riskInfo.safetyScore);
    if (safetyScore != null) return -safetyScore;
    const riskScore = routeData.riskInfo && toNumber(routeData.riskInfo.totalRiskScore);
    return riskScore != null ? riskScore : Number.POSITIVE_INFINITY;
}

function getBalancedRankValue(routeData, minDuration, maxDuration, minRisk, maxRisk) {
    const duration = getRouteDurationSeconds(routeData);
    const durationSpan = Math.max(1, maxDuration - minDuration);
    const durationNorm = Number.isFinite(duration) ? (duration - minDuration) / durationSpan : 1;

    if (isInsufficientData(routeData.riskInfo)) {
        return 0.65 + durationNorm * 0.35;
    }

    const safetyScore = routeData.riskInfo && toNumber(routeData.riskInfo.safetyScore);
    let riskNorm;
    if (safetyScore != null) {
        riskNorm = 1 - Math.min(100, Math.max(0, safetyScore)) / 100;
    } else {
        const riskScore = toNumber(routeData.riskInfo.totalRiskScore);
        const riskSpan = Math.max(0.0001, maxRisk - minRisk);
        riskNorm = riskScore != null ? (riskScore - minRisk) / riskSpan : 1;
    }
    return riskNorm * 0.6 + durationNorm * 0.4;
}

function rankRoutesForMode(routesWithRisk, mode, recommendations) {
    const ranked = routesWithRisk.slice();
    const durations = ranked.map(getRouteDurationSeconds).filter(Number.isFinite);
    const minDuration = durations.length ? Math.min(...durations) : 0;
    const maxDuration = durations.length ? Math.max(...durations) : 1;
    const riskValues = ranked
        .map((routeData) => routeData.riskInfo && toNumber(routeData.riskInfo.totalRiskScore))
        .filter((value) => value != null);
    const minRisk = riskValues.length ? Math.min(...riskValues) : 0;
    const maxRisk = riskValues.length ? Math.max(...riskValues) : 1;

    ranked.sort((a, b) => {
        if (mode === "fastest") {
            return getRouteDurationSeconds(a) - getRouteDurationSeconds(b);
        }
        if (mode === "balanced") {
            return getBalancedRankValue(a, minDuration, maxDuration, minRisk, maxRisk)
                - getBalancedRankValue(b, minDuration, maxDuration, minRisk, maxRisk);
        }
        return getSafetyRankValue(a) - getSafetyRankValue(b);
    });

    const recommendedIndex = recommendations && recommendations[mode];
    if (recommendedIndex != null) {
        const matchAt = ranked.findIndex((routeData) => routeData.originalIndex === recommendedIndex);
        if (matchAt > 0) {
            const [picked] = ranked.splice(matchAt, 1);
            ranked.unshift(picked);
        }
    }

    return ranked;
}

function renderRankedRoutes() {
    const ranked = rankRoutesForMode(lastScoredRoutes, currentRouteMode, lastRecommendations);
    selectedRouteIndex = null;
    clearMapObjects();
    drawRoutesWithRisk(ranked);
    showRouteDetailsWithRisk(ranked);
    updateTripContextFromRoutes(ranked);
}

function updateTripContextFromRoutes(rankedRoutes) {
    const preferred = rankedRoutes && rankedRoutes[0];
    if (!preferred || !preferred.route || !preferred.route.legs || !preferred.route.legs[0]) {
        setSafeArrivalRouteContext(null);
        return;
    }

    const leg = preferred.route.legs[0];
    const durationSeconds = getRouteDurationSeconds(preferred);
    const expectedMinutes = Number.isFinite(durationSeconds)
        ? Math.min(1440, Math.max(1, Math.round(durationSeconds / 60)))
        : Math.min(1440, Math.max(1, Math.round((leg.duration && leg.duration.value ? leg.duration.value : 600) / 60)));

    setSafeArrivalRouteContext({
        originLat: leg.start_location.lat(),
        originLon: leg.start_location.lng(),
        destLat: leg.end_location.lat(),
        destLon: leg.end_location.lng(),
        expectedMinutes,
        routeLabel: preferred.riskInfo && preferred.riskInfo.routeName
            ? preferred.riskInfo.routeName
            : `Route ${preferred.originalIndex + 1}`
    });
}


// ===================================================
// Route Calculation (fully retained)
// ===================================================
async function calculateRoute() {
    const origin = document.getElementById("location-input").value;
    const destination = document.querySelector(".search-destination").value;

    if (!origin || !destination) {
        alert("请输入起点和终点");
        return;
    }

    showLoadingIndicator();

    directionsService.route({
        origin,
        destination,
        travelMode: "DRIVING",
        provideRouteAlternatives: true,
    }, async (result, status) => {

        if (status !== "OK") {
            hideLoadingIndicator();
            alert("Route planning failed: " + status);
            return;
        }

        clearMapObjects();
        
        // Call risk scoring API
        const scored = await calculateRouteRisk(result);
        lastScoredRoutes = scored.routes;
        lastRecommendations = scored.recommendations;
        showRouteModeTabs(lastScoredRoutes.length > 0);
        renderRankedRoutes();
        
        hideLoadingIndicator();
    });
}


// ---------- Call Risk Scoring API ----------
async function calculateRouteRisk(result) {
    const fallbackRoutes = result.routes.slice(0, 3).map((route, index) => ({
        route: route,
        riskInfo: null,
        originalIndex: index
    }));

    try {
        const routes = result.routes.slice(0, 3);
        
        // Build request data
        const requestData = {
            departureTime: new Date().toISOString(),
            routes: routes.map(route => ({
                summary: route.summary,
                legs: route.legs.map(leg => ({
                    distance: leg.distance,
                    duration: leg.duration,
                    steps: leg.steps.map(step => ({
                        instructions: step.instructions || '',
                        start_location: {
                            lat: step.start_location.lat(),
                            lng: step.start_location.lng()
                        },
                        end_location: {
                            lat: step.end_location.lat(),
                            lng: step.end_location.lng()
                        },
                        distance: step.distance,
                        duration: step.duration,
                        polyline: step.polyline ? {
                            points: step.polyline.points || step.polyline
                        } : null
                    }))
                }))
            }))
        };

        console.log('🎯 发送路线风险评分请求...');
        const response = await fetch(window.APP_CONTEXT + '/route-risk', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(requestData)
        });

        if (!response.ok) {
            throw new Error(`风险评分API返回错误: ${response.status}`);
        }

        const riskData = await response.json();
        console.log('✅ Received risk scoring data:', riskData);

        const riskRoutes = riskData && Array.isArray(riskData.routes) ? riskData.routes : [];

        // Merge risk data with original routes, keeping originalIndex aligned
        return {
            recommendations: riskData && riskData.recommendations ? riskData.recommendations : null,
            routes: routes.map((route, index) => ({
                route: route,
                riskInfo: riskRoutes[index] || null,
                originalIndex: index
            }))
        };
    } catch (error) {
        console.error('❌ Risk scoring failed:', error);
        // If risk scoring fails, return routes without risk info
        return {
            recommendations: null,
            routes: fallbackRoutes
        };
    }
}

// ---------- Draw Multiple Routes with Risk ----------
function drawRoutesWithRisk(routesWithRisk) {
    // Create bounds object for auto-zoom
    const bounds = new google.maps.LatLngBounds();
    
    routesWithRisk.forEach((routeData, index) => {
        const route = routeData.route;
        const presentation = getRouteRiskPresentation(routeData.riskInfo);
        const strokeColor = presentation.color;

        const line = new google.maps.Polyline({
            map,
            path: route.overview_path,
            strokeColor: strokeColor,
            strokeOpacity: 0.7,
            strokeWeight: 4
        });

        routePolylines.push(line);
        routeStrokeColors.push(strokeColor);
        
        // Add all route points to bounds (only first route needed)
        if (index === 0) {
            route.overview_path.forEach(point => {
                bounds.extend(point);
            });
        }
    });

    const firstRoute = routesWithRisk[0].route;
    const firstLeg = firstRoute.legs[0];
    addMarker(firstLeg.start_location);
    addMarker(firstLeg.end_location);
    
    // Extend bounds to include start/end markers
    bounds.extend(firstLeg.start_location);
    bounds.extend(firstLeg.end_location);
    
    // Auto-adjust map view to show all routes
    map.fitBounds(bounds);
    
    // Optional: Add padding for comfortable view
    setTimeout(() => {
        const zoom = map.getZoom();
        if (zoom > 15) {
            map.setZoom(15); // Limit max zoom if too close
        }
    }, 100);
}

// ---------- Draw Multiple Routes (old version, kept as fallback) ----------
function drawRoutes(result) {
    const routes = result.routes.slice(0, 3);
    const bounds = new google.maps.LatLngBounds();

    routes.forEach((route, index) => {
        const line = new google.maps.Polyline({
            map,
            path: route.overview_path,
            strokeColor: "#888",
            strokeOpacity: 0.7,
            strokeWeight: 4
        });

        routePolylines.push(line);
        routeStrokeColors.push("#888");
        
        // Add first route points to bounds
        if (index === 0) {
            route.overview_path.forEach(point => {
                bounds.extend(point);
            });
        }
    });

    const firstLeg = result.routes[0].legs[0];
    addMarker(firstLeg.start_location);
    addMarker(firstLeg.end_location);
    
    // Extend bounds to include markers
    bounds.extend(firstLeg.start_location);
    bounds.extend(firstLeg.end_location);
    
    // Auto-adjust map view
    map.fitBounds(bounds);
    
    // Limit max zoom level
    setTimeout(() => {
        const zoom = map.getZoom();
        if (zoom > 15) {
            map.setZoom(15);
        }
    }, 100);
}


function formatScoreDisplay(riskInfo) {
    if (!riskInfo || isInsufficientData(riskInfo)) {
        return "Score unavailable";
    }
    const safetyScore = toNumber(riskInfo.safetyScore);
    if (safetyScore != null) {
        return `Safety: ${safetyScore.toFixed(0)}/100`;
    }
    const riskScore = toNumber(riskInfo.totalRiskScore);
    if (riskScore == null) return "Score unavailable";
    return `Risk Score: ${riskScore.toFixed(2)}`;
}

function appendFactorCards(content, riskInfo) {
    const factors = riskInfo && Array.isArray(riskInfo.factors) ? riskInfo.factors : [];
    if (factors.length === 0 && !(riskInfo && (riskInfo.coverage != null || riskInfo.dataStatus))) {
        return;
    }

    const wrap = document.createElement("div");
    wrap.className = "factor-cards";

    const heading = document.createElement("div");
    heading.className = "factor-cards-heading";
    heading.textContent = "Safety factors";
    wrap.appendChild(heading);

    if (riskInfo && (riskInfo.coverage != null || riskInfo.dataStatus || riskInfo.modelVersion)) {
        const meta = document.createElement("div");
        meta.className = "factor-meta";
        const bits = [];
        if (riskInfo.dataStatus) bits.push(`Data: ${riskInfo.dataStatus}`);
        const coverage = toNumber(riskInfo.coverage);
        if (coverage != null) bits.push(`Coverage: ${Math.round(coverage * 100)}%`);
        meta.textContent = bits.join(" · ");
        wrap.appendChild(meta);
    }

    factors.forEach((factor) => {
        const card = document.createElement("div");
        card.className = "factor-card";

        const title = document.createElement("div");
        title.className = "factor-card-title";
        title.textContent = factor.label || factor.key || "Factor";
        card.appendChild(title);

        const points = document.createElement("div");
        points.className = "factor-card-points";
        const pointValue = toNumber(factor.points);
        const maxPoints = toNumber(factor.maxPoints);
        if (pointValue != null && maxPoints != null) {
            points.textContent = `${pointValue.toFixed(1)} / ${maxPoints.toFixed(0)} pts`;
        } else if (pointValue != null) {
            points.textContent = `${pointValue.toFixed(1)} pts`;
        } else {
            points.textContent = "Points unavailable";
        }
        card.appendChild(points);

        if (factor.evidence) {
            const evidence = document.createElement("p");
            evidence.className = "factor-card-evidence";
            evidence.textContent = factor.evidence;
            card.appendChild(evidence);
        }

        const footerBits = [];
        if (factor.window) footerBits.push(factor.window);
        if (factor.source) footerBits.push(factor.source);
        if (footerBits.length > 0) {
            const footer = document.createElement("div");
            footer.className = "factor-card-footer";
            footer.textContent = footerBits.join(" · ");
            card.appendChild(footer);
        }

        wrap.appendChild(card);
    });

    content.appendChild(wrap);
}

// ---------- Show Route Details with Risk ----------
function showRouteDetailsWithRisk(routesWithRisk) {
    const container = document.getElementById("route-details");
    container.innerHTML = "";

    routesWithRisk.forEach((routeData, index) => {
        const route = routeData.route;
        const riskInfo = routeData.riskInfo;
        const leg = route.legs[0];
        const presentation = getRouteRiskPresentation(riskInfo);

        const block = document.createElement("div");
        block.className = "route-block";
        block.dataset.originalIndex = String(routeData.originalIndex);
        block.classList.add(presentation.blockClass);

        const header = document.createElement("div");
        header.className = "route-header";

        const title = document.createElement("div");
        title.className = "route-title";

        const routeNumber = document.createElement("span");
        routeNumber.className = "route-number";
        routeNumber.textContent = `Route ${index + 1}`;
        title.appendChild(routeNumber);

        if (index === 0) {
            const recommendBadge = document.createElement("span");
            recommendBadge.className = "recommend-badge";
            recommendBadge.textContent = currentRouteMode === "fastest"
                ? "Fastest"
                : currentRouteMode === "balanced"
                    ? "Balanced pick"
                    : "Safest";
            title.appendChild(recommendBadge);
        }

        const riskBadge = document.createElement("span");
        riskBadge.className = `risk-label ${presentation.css}`;
        riskBadge.textContent = presentation.label;
        title.appendChild(riskBadge);

        const riskScoreDisplay = document.createElement("span");
        riskScoreDisplay.className = "risk-score";
        riskScoreDisplay.textContent = formatScoreDisplay(riskInfo);
        title.appendChild(riskScoreDisplay);

        const info = document.createElement("div");
        info.className = "route-info";
        const infoText = document.createElement("span");
        const distanceText = riskInfo && riskInfo.distanceMeters != null
            ? `${(riskInfo.distanceMeters / 1000).toFixed(1)} km`
            : (leg.distance && leg.distance.text ? leg.distance.text : "");
        const durationText = riskInfo && riskInfo.durationSeconds != null
            ? `${Math.round(riskInfo.durationSeconds / 60)} min`
            : (leg.duration && leg.duration.text ? leg.duration.text : "");
        infoText.textContent = `${distanceText} • ${durationText}`;
        const arrow = document.createElement("span");
        arrow.className = "arrow";
        arrow.textContent = "▼";
        info.appendChild(infoText);
        info.appendChild(arrow);

        header.appendChild(title);
        header.appendChild(info);

        const content = document.createElement("div");
        content.className = "route-content";

        const stepRisks = getStepRisks(riskInfo);
        const highRiskSteps = stepRisks.filter(isHighRiskStep);
        if (highRiskSteps.length > 0) {
            const warning = document.createElement("div");
            warning.className = "risk-warning";
            warning.textContent = `This route contains ${highRiskSteps.length} high-risk segments`;
            content.appendChild(warning);
        } else if (isInsufficientData(riskInfo)) {
            const warning = document.createElement("div");
            warning.className = "risk-warning insufficient";
            warning.textContent = "Safety data is incomplete for this route, so it is not treated as safe.";
            content.appendChild(warning);
        }

        appendFactorCards(content, riskInfo);
        
        // Navigation steps. Google step.instructions may contain <b> tags.
        const list = document.createElement("ol");
        leg.steps.forEach((step, stepIndex) => {
            const item = document.createElement("li");
            const stepRisk = stepRisks[stepIndex];
            if (isHighRiskStep(stepRisk)) {
                const badge = document.createElement("span");
                badge.className = "step-risk-high";
                badge.textContent = "⚠️";
                item.appendChild(badge);
            } else if (isMediumRiskStep(stepRisk)) {
                const badge = document.createElement("span");
                badge.className = "step-risk-medium";
                badge.textContent = "⚡";
                item.appendChild(badge);
            }

            const instruction = document.createElement("span");
            instruction.innerHTML = sanitizeGoogleInstruction(step.instructions);
            item.appendChild(instruction);

            const distance = document.createElement("span");
            const stepDistance = step.distance && step.distance.text ? step.distance.text : "";
            distance.textContent = stepDistance ? ` (${stepDistance})` : "";
            item.appendChild(distance);

            list.appendChild(item);
        });
        content.appendChild(list);

        header.addEventListener("click", (e) => {
            e.stopPropagation();
            content.classList.toggle("open");
            header.querySelector(".arrow").classList.toggle("open");
        });

        block.addEventListener("mouseenter", () => highlightRoute(index));
        block.addEventListener("mouseleave", () => {
            if (selectedRouteIndex !== index) resetRoute(index);
        });

        block.addEventListener("click", () => {
            selectedRouteIndex = index;
            highlightExclusive(index);
            updateTripContextFromRoutes([routeData]);
        });

        block.appendChild(header);
        block.appendChild(content);
        container.appendChild(block);
    });
}

// ---------- Highlight ----------
function highlightRoute(i) {
    if (!routePolylines[i]) return;
    routePolylines[i].setOptions({
        strokeColor: "#1976ff",
        strokeWeight: 6,
        strokeOpacity: 1
    });
}

function resetRoute(i) {
    if (!routePolylines[i]) return;
    routePolylines[i].setOptions({
        strokeColor: routeStrokeColors[i] || UNKNOWN_ROUTE_COLOR,
        strokeOpacity: 0.7,
        strokeWeight: 4
    });
}

function highlightExclusive(i) {
    routePolylines.forEach((pl, idx) => {
        if (idx === i) {
            pl.setOptions({
                strokeColor: "#1976ff",
                strokeWeight: 6,
                strokeOpacity: 1
            });
        } else {
            pl.setOptions({
                strokeColor: routeStrokeColors[idx] || UNKNOWN_ROUTE_COLOR,
                strokeOpacity: 0.25,
                strokeWeight: 3
            });
        }
    });
}

// Mount initMap to window for Google Maps API callback
// Must mount immediately on module load, as Google Maps API may load asynchronously
window.initMap = initMap;

console.log("map.js loaded (with crime integration).");
