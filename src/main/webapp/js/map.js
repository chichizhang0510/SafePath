import { loadCrimeByRange, renderCrimeList, addCrimeMarkers, getAllCachedCrimes, initFilters, showLoadingIndicator, hideLoadingIndicator } from "./crime.js";

let map;
let directionsService;

let routePolylines = [];   // Route polylines
let markers = [];          // Start and end point markers
let selectedRouteIndex = null;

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

    // Initialize filters
    // loadCrimeTypes(); // Load crime type options - removed
    initFilters(); // Set up filter event listeners

    // Load crime data after map is initially loaded
    google.maps.event.addListenerOnce(map, "idle", () => {
        refreshCrimeByMapBounds();
    });

    // Auto-load data when user drags or zooms the map
    map.addListener("idle", refreshCrimeByMapBounds);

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

    // Show loading indicator
    showLoadingIndicator();

    try {
        // Call crime.js API, default 180 days (half year)
        const { crimes, total } = await loadCrimeByRange(minLat, maxLat, minLon, maxLon);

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

    markers.forEach(m => m.setMap(null));
    markers = [];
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
        const routesWithRisk = await calculateRouteRisk(result);
        
        // Sort by risk score (low to high)
        const sortedRoutes = sortRoutesByRisk(routesWithRisk);
        
        // Display sorted routes
        drawRoutesWithRisk(sortedRoutes);
        showRouteDetailsWithRisk(sortedRoutes);
        
        hideLoadingIndicator();
    });
}


// ---------- Call Risk Scoring API ----------
async function calculateRouteRisk(result) {
    try {
        const routes = result.routes.slice(0, 3);
        
        // Build request data
        const requestData = {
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

        // Merge risk data with original routes
        return routes.map((route, index) => ({
            route: route,
            riskInfo: riskData.routes[index],
            originalIndex: index
        }));
    } catch (error) {
        console.error('❌ Risk scoring failed:', error);
        // If risk scoring fails, return routes without risk info
        return result.routes.slice(0, 3).map((route, index) => ({
            route: route,
            riskInfo: null,
            originalIndex: index
        }));
    }
}

// ---------- Sort Routes by Risk Score ----------
function sortRoutesByRisk(routesWithRisk) {
    return routesWithRisk.sort((a, b) => {
        // Keep original order if no risk info
        if (!a.riskInfo || !b.riskInfo) return 0;
        
        // Sort by risk score from low to high
        return a.riskInfo.totalRiskScore - b.riskInfo.totalRiskScore;
    });
}

// ---------- Draw Multiple Routes with Risk ----------
function drawRoutesWithRisk(routesWithRisk) {
    // Create bounds object for auto-zoom
    const bounds = new google.maps.LatLngBounds();
    
    routesWithRisk.forEach((routeData, index) => {
        const route = routeData.route;
        const riskInfo = routeData.riskInfo;
        
        // Choose color based on risk level (purple-blue theme)
        let strokeColor = "#84fab0";  // Default teal (safe)
        if (riskInfo) {
            const riskScore = riskInfo.totalRiskScore;
            if (riskScore >= 7) {
                strokeColor = "#f5576c";  // High risk - purple-red
            } else if (riskScore >= 4) {
                strokeColor = "#764ba2";  // Medium risk - dark purple
            } else if (riskScore >= 2) {
                strokeColor = "#667eea";  // Low risk - purple-blue
            }
        }

        const line = new google.maps.Polyline({
            map,
            path: route.overview_path,
            strokeColor: strokeColor,
            strokeOpacity: 0.7,
            strokeWeight: 4
        });

        routePolylines.push(line);
        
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


// ---------- Show Route Details with Risk ----------
function showRouteDetailsWithRisk(routesWithRisk) {
    const container = document.getElementById("route-details");
    container.innerHTML = "";

    routesWithRisk.forEach((routeData, index) => {
        const route = routeData.route;
        const riskInfo = routeData.riskInfo;
        const leg = route.legs[0];

        const block = document.createElement("div");
        block.className = "route-block";
        
        // Add class based on risk level
        if (riskInfo) {
            const riskScore = riskInfo.totalRiskScore;
            if (riskScore >= 7) {
                block.classList.add("risk-high");
            } else if (riskScore >= 4) {
                block.classList.add("risk-medium");
            } else if (riskScore >= 2) {
                block.classList.add("risk-low");
            } else {
                block.classList.add("risk-very-low");
            }
        }

        const header = document.createElement("div");
        header.className = "route-header";
        
        // Risk label and score
        let riskBadge = '';
        let riskScoreDisplay = '';
        if (riskInfo) {
            const riskScore = riskInfo.totalRiskScore;
            let riskLevel = '';
            let riskColor = '';
            
            if (riskScore >= 7) {
                riskLevel = 'High Risk';
                riskColor = 'high';
            } else if (riskScore >= 4) {
                riskLevel = 'Medium Risk';
                riskColor = 'medium';
            } else if (riskScore >= 2) {
                riskLevel = 'Low Risk';
                riskColor = 'low';
            } else {
                riskLevel = 'Safe';
                riskColor = 'safe';
            }
            
            riskBadge = `<span class="risk-label ${riskColor}">${riskLevel}</span>`;
            riskScoreDisplay = `<span class="risk-score">Risk Score: ${riskScore.toFixed(1)}</span>`;
        }
        
        // Recommend badge (for safest route)
        const recommendBadge = index === 0 && riskInfo ? '<span class="recommend-badge">⭐ Best Route</span>' : '';
        
        header.innerHTML = `
            <div class="route-title">
                <span class="route-number">Route ${index + 1}</span>
                ${recommendBadge}
                ${riskBadge}
                ${riskScoreDisplay}
            </div>
            <div class="route-info">
                <span>${leg.distance.text} • ${leg.duration.text}</span>
                <span class="arrow">▼</span>
            </div>
        `;

        const content = document.createElement("div");
        content.className = "route-content";

        let contentHTML = "";
        
        // Add risk details
        if (riskInfo && riskInfo.steps && riskInfo.steps.length > 0) {
            const highRiskSteps = riskInfo.steps.filter(step => step.riskScore >= 5);
            if (highRiskSteps.length > 0) {
                contentHTML += `
                    <div class="risk-warning">
                        ⚠️ This route contains ${highRiskSteps.length} high-risk segments
                    </div>
                `;
            }
        }
        
        // Navigation steps
        contentHTML += "<ol>";
        leg.steps.forEach((step, stepIndex) => {
            let stepRiskBadge = '';
            if (riskInfo && riskInfo.steps && riskInfo.steps[stepIndex]) {
                const stepRisk = riskInfo.steps[stepIndex].riskScore;
                if (stepRisk >= 5) {
                    stepRiskBadge = '<span class="step-risk-high">⚠️</span>';
                } else if (stepRisk >= 3) {
                    stepRiskBadge = '<span class="step-risk-medium">⚡</span>';
                }
            }
            contentHTML += `<li>${stepRiskBadge} ${step.instructions} (${step.distance.text})</li>`;
        });
        contentHTML += "</ol>";
        content.innerHTML = contentHTML;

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
        });

        block.appendChild(header);
        block.appendChild(content);
        container.appendChild(block);
    });
}

// ---------- Show Route Details (old version, kept as fallback) ----------
function showRouteDetails(result) {
    const container = document.getElementById("route-details");
    container.innerHTML = "";

    const routes = result.routes.slice(0, 3);

    routes.forEach((route, index) => {
        const leg = route.legs[0];

        const block = document.createElement("div");
        block.className = "route-block";

        const header = document.createElement("div");
        header.className = "route-header";
        header.innerHTML = `
            <span>Route ${index + 1}</span>
            <span>${leg.distance.text} • ${leg.duration.text}</span>
            <span class="arrow">▼</span>
        `;

        const content = document.createElement("div");
        content.className = "route-content";

        let list = "<ol>";
        leg.steps.forEach(step => {
            list += `<li>${step.instructions} (${step.distance.text})</li>`;
        });
        list += "</ol>";
        content.innerHTML = list;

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
        });

        block.appendChild(header);
        block.appendChild(content);
        container.appendChild(block);
    });
}


// ---------- Highlight ----------
function highlightRoute(i) {
    routePolylines[i].setOptions({
        strokeColor: "#1976ff",
        strokeWeight: 6,
        strokeOpacity: 1
    });
}

function resetRoute(i) {
    routePolylines[i].setOptions({
        strokeColor: "#888",
        strokeOpacity: 0.6,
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
                strokeColor: "#bbb",
                strokeOpacity: 0.2,
                strokeWeight: 3
            });
        }
    });
}

// Mount initMap to window for Google Maps API callback
// Must mount immediately on module load, as Google Maps API may load asynchronously
window.initMap = initMap;

console.log("map.js loaded (with crime integration).");
