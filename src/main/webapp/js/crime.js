// =============================
// crime.js — Responsible for loading crime data, rendering lists, and plotting markers
// =============================

// Backend API base path, auto-adapt context
const APP_CONTEXT = (window.APP_CONTEXT || '').replace(/\/$/, '');
const BASE_URL = `${APP_CONTEXT}/crime-report`;

// Global variable: crime markers array
export let crimeMarkers = [];

// Pagination state
const PAGE_SIZE = 20;
const MAX_FETCH_LIMIT = 1000;
let currentOffset = 0;
let currentLimit = PAGE_SIZE;
let hasMoreData = false;
let currentCenter = null;
let currentRadius = null;
let cachedCrimes = [];
let currentTotalCount = 0;
let cachedMapMarkers = [];

// Filter state
let currentFilters = {
    distance: 1000, // Default 1km
    crimeTypes: [], // Selected crime types
    timeRange: 168 // Default 7 days
};

export function getAllCachedCrimes() {
    return cachedCrimes;
}

export function escapeHtml(value) {
    if (value == null) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function normalizeCrimeList(payload) {
    if (Array.isArray(payload)) return payload;
    if (payload && Array.isArray(payload.crimes)) return payload.crimes;
    return [];
}

export function getRemainingCrimeCount() {
    return Math.max(0, cachedCrimes.length - currentOffset);
}

// =============================
// Filter-related Functions
// =============================

// Loading state management
let isLoadingData = false;

// Show/hide loading indicator
export function showLoadingIndicator() {
    const container = document.querySelector(".alert-list");
    if (!container) return;

    // Remove existing loading indicator
    const existingLoader = container.querySelector('.loading-indicator');
    if (existingLoader) existingLoader.remove();

    const loader = document.createElement('div');
    loader.className = 'loading-indicator';
    loader.innerHTML = `
        <div class="loading-spinner">
            <div class="spinner"></div>
            <span>Loading crimes...</span>
        </div>
    `;
    container.insertBefore(loader, container.firstChild);
}

export function hideLoadingIndicator() {
    const loader = document.querySelector('.loading-indicator');
    if (loader) loader.remove();
}

// Load crime types to filter
export async function loadCrimeTypes() {
    try {
        const url = `${BASE_URL}?action=types`;
        console.log('📡 Loading crime types from:', url);

        const res = await fetch(url);
        console.log('📡 Response status:', res.status, res.statusText);

        if (!res.ok) {
            const errorText = await res.text();
            console.error('❌ API Error response:', errorText);
            throw new Error(`HTTP ${res.status}: ${res.statusText} - ${errorText}`);
        }

        const crimeTypes = await res.json();
        console.log('✅ Received crime types:', crimeTypes);

        const dropdownContent = document.getElementById('type-dropdown-content');

        // Clear existing options
        dropdownContent.innerHTML = '';

        if (!crimeTypes || crimeTypes.length === 0) {
            dropdownContent.innerHTML = '<div class="dropdown-loading">No crime types found in database</div>';
            console.warn('⚠️ No crime types returned from API');
            return;
        }

        // Add "Select All" option
        const selectAllDiv = document.createElement('div');
        selectAllDiv.className = 'dropdown-option';
        selectAllDiv.innerHTML = `
            <input type="checkbox" id="type-select-all" value="">
            <label for="type-select-all">Select All Types</label>
        `;
        dropdownContent.appendChild(selectAllDiv);

        // Add crime type options
        crimeTypes.forEach(type => {
            const optionDiv = document.createElement('div');
            optionDiv.className = 'dropdown-option';
            const safeId = `type-${String(type).replace(/[^a-zA-Z0-9_-]+/g, '-').toLowerCase()}`;
            const input = document.createElement('input');
            input.type = 'checkbox';
            input.id = safeId;
            input.value = type;
            const label = document.createElement('label');
            label.htmlFor = safeId;
            label.textContent = type;
            optionDiv.appendChild(input);
            optionDiv.appendChild(label);
            dropdownContent.appendChild(optionDiv);
        });

        console.log(`✅ Loaded ${crimeTypes.length} crime types:`, crimeTypes);
    } catch (error) {
        console.error('❌ Failed to load crime types:', error);
        console.error('❌ Error details:', error.message);
        console.error('❌ Error stack:', error.stack);

        const dropdownContent = document.getElementById('type-dropdown-content');
        dropdownContent.innerHTML = `
            <div class="dropdown-loading" style="color: #dc3545;">
                Error: ${escapeHtml(error.message)}<br>
                Check browser console for details
            </div>
        `;
    }
}

// Initialize filter event listeners
export function initFilters() {
    // Distance filter
    document.getElementById('distance-filter').addEventListener('change', async (e) => {
        currentFilters.distance = parseInt(e.target.value);
        console.log('📏 Distance filter changed to:', currentFilters.distance);
        await reloadCrimeData();
    });

    // Time range filter
    document.getElementById('time-filter').addEventListener('change', async (e) => {
        currentFilters.timeRange = parseInt(e.target.value);
        console.log('🕐 Time filter changed to:', currentFilters.timeRange, 'hours');
        await reloadCrimeData();
    });
}

// Reload crime data (with loading indicator)
async function reloadCrimeData() {
    if (isLoadingData) {
        console.log('⚠️ Data loading already in progress, skipping...');
        return;
    }

    if (!currentCenter) {
        console.log('⚠️ No current center available, skipping reload');
        return;
    }

    isLoadingData = true;
    showLoadingIndicator();

    try {
        const result = await loadCrimeByRange(
            currentCenter.minLat,
            currentCenter.maxLat,
            currentCenter.minLon,
            currentCenter.maxLon
        );
        
        // Re-render list and markers
        const crimes = Array.isArray(result) ? result : (result && Array.isArray(result.crimes) ? result.crimes : []);
        renderCrimeList(crimes, false);
        addCrimeMarkers(crimes, false);
        console.log('✅ Crime data reloaded successfully:', crimes.length, 'crimes');
    } catch (error) {
        console.error('❌ Failed to reload crime data:', error);
    } finally {
        isLoadingData = false;
        hideLoadingIndicator();
    }
}

// Update crime type filter state
function updateCrimeTypeFilter() {
    const checkedBoxes = document.querySelectorAll('#type-dropdown-content input[type="checkbox"]:checked:not(#type-select-all)');
    currentFilters.crimeTypes = Array.from(checkedBoxes).map(cb => cb.value);

    // Update display text
    const selectedText = document.getElementById('type-selected-text');
    if (currentFilters.crimeTypes.length === 0) {
        selectedText.textContent = 'Select crime types...';
    } else if (currentFilters.crimeTypes.length === 1) {
        selectedText.textContent = currentFilters.crimeTypes[0];
    } else {
        selectedText.textContent = `${currentFilters.crimeTypes.length} types selected`;
    }

    console.log('🏷️ Crime type filter changed to:', currentFilters.crimeTypes);
}

// =============================
// API Call - Use filter API (query by center + radius)
// =============================
export async function loadCrimeByRange(minLat, maxLat, minLon, maxLon, days = 180) {
    // Calculate map center point
    const centerLat = (minLat + maxLat) / 2;
    const centerLon = (minLon + maxLon) / 2;
    
    // Use distance setting from filter, not map bounds
    const radius = currentFilters.distance;

    // Save current query parameters
    currentCenter = { lat: centerLat, lon: centerLon, minLat, maxLat, minLon, maxLon };
    currentRadius = radius;

    // Use time range from filter
    const endTime = new Date();
    const startTime = new Date(endTime.getTime() - currentFilters.timeRange * 60 * 60 * 1000);

    const params = new URLSearchParams({
        action: "filter",
        lat: centerLat,
        lon: centerLon,
        radius: radius,
        timeStart: startTime.toISOString().slice(0, 19),
        timeEnd: endTime.toISOString().slice(0, 19),
        limit: MAX_FETCH_LIMIT
    });

    // Add crime type filter
    if (currentFilters.crimeTypes.length > 0) {
        params.set("crimeTypes", currentFilters.crimeTypes.join(","));
    }

    const url = `${BASE_URL}?${params.toString()}`;

    console.log("📡 Fetch crimes (filter API):", url);
    console.log("📡 Parameters:", { centerLat, centerLon, radius, timeRange: currentFilters.timeRange, crimeTypes: currentFilters.crimeTypes });

    try {
        const res = await fetch(url);
        console.log("📡 Response status:", res.status, res.statusText);
        if (!res.ok) {
            const errorText = await res.text();
            console.error("❌ Crime fetch error:", res.status, res.statusText);
            console.error("❌ Error response:", errorText);
            return { crimes: [], total: 0 };
        }
        
        const responseData = await res.json();
        console.log("✅ Received response:", responseData);
        
        // Accept both {count, crimes: [...]} and a raw [] payload
        const crimes = normalizeCrimeList(responseData);
        
        console.log(`✅ Loaded ${crimes.length} crimes`);
        
        // Filter out invalid data without coordinates (filter API should have coordinates)
        const validData = crimes.filter(c => 
            c.latitude != null && 
            c.longitude != null && 
            !isNaN(c.latitude) && 
            !isNaN(c.longitude)
        );
        
        const invalidCount = crimes.length - validData.length;
        if (invalidCount > 0) {
            console.warn(`⚠️ Filtered out ${invalidCount} crimes without valid coordinates`);
        }
        
        console.log("✅ Valid crimes with coordinates:", validData.length);
        
        cachedCrimes = validData;
        currentTotalCount = cachedCrimes.length;
        currentOffset = cachedCrimes.length; // Display all directly
        hasMoreData = false; // No pagination needed

        return { crimes: cachedCrimes, total: cachedCrimes.length };
    } catch (e) {
        console.error("❌ Network error:", e);
        console.error("❌ Error details:", e.message);
        cachedCrimes = [];
        currentTotalCount = 0;
        currentOffset = 0;
        hasMoreData = false;
        return { crimes: [], total: 0 };
    }
}

// =============================
// Load More Data
// =============================
export async function loadMoreCrimes() {
    if (currentOffset >= cachedCrimes.length) {
        hasMoreData = false;
        return [];
    }

    const nextChunk = cachedCrimes.slice(currentOffset, currentOffset + PAGE_SIZE);
    currentOffset += nextChunk.length;
    hasMoreData = currentOffset < cachedCrimes.length;
    return nextChunk;
}

// =============================
// Helper Functions (placed before for use by createCrimeCard)
// =============================

// Get crime type info
function getCrimeTypeInfo(crime) {
    // Use actual crime type data
    const offenseTypes = crime.offenseTypes || [];
    const primaryType = (crime.crimeType || '').toLowerCase();
    
    // Combine all offense types into string for matching
    const allTypes = [...offenseTypes, primaryType].join(' ').toLowerCase();
    
    // Determine based on actual crime type
    if (allTypes.includes('assault') || allTypes.includes('homicide') || 
        allTypes.includes('rape') || allTypes.includes('robbery')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Violent Crime',
            icon: '⚠️',
            severity: 'high',
            severityLabel: 'HIGH',
            types: offenseTypes
        };
    } else if (allTypes.includes('burglary') || allTypes.includes('theft') || 
               allTypes.includes('larceny') || allTypes.includes('stolen')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Property Crime',
            icon: '🏠',
            severity: 'medium',
            severityLabel: 'MEDIUM',
            types: offenseTypes
        };
    } else if (allTypes.includes('vandalism') || allTypes.includes('property damage') || 
               allTypes.includes('trespass')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Vandalism',
            icon: '🚧',
            severity: 'low',
            severityLabel: 'LOW',
            types: offenseTypes
        };
    } else if (allTypes.includes('drug') || allTypes.includes('narcotic')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Drug Related',
            icon: '💊',
            severity: 'medium',
            severityLabel: 'MEDIUM',
            types: offenseTypes
        };
    } else if (allTypes.includes('fraud') || allTypes.includes('forgery') || 
               allTypes.includes('embezzlement')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Fraud',
            icon: '💳',
            severity: 'medium',
            severityLabel: 'MEDIUM',
            types: offenseTypes
        };
    } else if (allTypes.includes('vehicle') || allTypes.includes('motor')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Vehicle Crime',
            icon: '🚗',
            severity: 'medium',
            severityLabel: 'MEDIUM',
            types: offenseTypes
        };
    } else if (allTypes.includes('weapon') || allTypes.includes('firearm')) {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Weapons Offense',
            icon: '🔫',
            severity: 'high',
            severityLabel: 'HIGH',
            types: offenseTypes
        };
    } else {
        return {
            title: offenseTypes.length > 0 ? offenseTypes[0] : 'Incident Report',
            icon: '📋',
            severity: 'low',
            severityLabel: 'INFO',
            types: offenseTypes
        };
    }
}

// Format time
function formatCrimeTime(datetime) {
    if (!datetime) return { date: 'Unknown', time: '' };
    
    const d = new Date(datetime);
    const dateStr = d.toLocaleDateString('en-US', { 
        month: 'short', 
        day: 'numeric', 
        year: 'numeric' 
    });
    const timeStr = d.toLocaleTimeString('en-US', { 
        hour: '2-digit', 
        minute: '2-digit',
        hour12: true
    });
    
    return { date: dateStr, time: timeStr };
}

// Calculate distance from current time
function getTimeAgo(datetime) {
    if (!datetime) return 'Unknown time';
    
    const now = new Date();
    const then = new Date(datetime);
    const diffMs = now - then;
    const diffMins = Math.floor(diffMs / 60000);
    const diffHours = Math.floor(diffMins / 60);
    const diffDays = Math.floor(diffHours / 24);
    
    if (diffMins < 60) return `${diffMins} min${diffMins !== 1 ? 's' : ''} ago`;
    if (diffHours < 24) return `${diffHours} hour${diffHours !== 1 ? 's' : ''} ago`;
    if (diffDays < 7) return `${diffDays} day${diffDays !== 1 ? 's' : ''} ago`;
    if (diffDays < 30) return `${Math.floor(diffDays / 7)} week${Math.floor(diffDays / 7) !== 1 ? 's' : ''} ago`;
    return `${Math.floor(diffDays / 30)} month${Math.floor(diffDays / 30) !== 1 ? 's' : ''} ago`;
}

// Highlight map marker
function highlightMarker(index) {
    if (crimeMarkers[index]) {
        crimeMarkers[index].setIcon({
            path: google.maps.SymbolPath.CIRCLE,
            scale: 10,
            fillColor: "#FF0000",
            fillOpacity: 1,
            strokeColor: "#8B0000",
            strokeWeight: 2
        });
        crimeMarkers[index].setZIndex(1000);
    }
}

// Unhighlight map marker
function unhighlightMarker(index) {
    if (crimeMarkers[index]) {
        crimeMarkers[index].setIcon({
            path: google.maps.SymbolPath.CIRCLE,
            scale: 6,
            fillColor: "#B8860B",
            fillOpacity: 0.8,
            strokeColor: "#8B6914",
            strokeWeight: 1.5
        });
        crimeMarkers[index].setZIndex(1);
    }
}

// Jump map to crime location
function centerMapOnCrime(lat, lng, zoom = 15) {
    if (window.map && lat && lng) {
        window.map.panTo({ lat, lng });
        if (zoom) {
            window.map.setZoom(zoom);
        }
    }
}

// Show crime details modal
function showCrimeDetails(crime) {
    const details = `
Crime Report Details

Report Number: ${crime.reportNumber || 'N/A'}
Location: ${crime.description || 'Unknown'}
Neighborhood: ${crime.neighborhood || 'N/A'}
Precinct: ${crime.precinct || 'N/A'}
Beat: ${crime.beat || 'N/A'}
Sector: ${crime.sector || 'N/A'}

Date/Time: ${crime.reportDatetime || 'Unknown'}

Offense Types:
${(crime.offenseTypes || []).join('\n- ') || 'None'}

Coordinates: ${crime.latitude?.toFixed(6)}, ${crime.longitude?.toFixed(6)}
    `.trim();
    
    alert(details);
}

// =============================
// Create Single Crime Card
// =============================
function createCrimeCard(crime, index) {
    const card = document.createElement("div");
    card.className = "crime-card";
    card.dataset.crimeIndex = index;
    
    // Get crime type info
    const crimeInfo = getCrimeTypeInfo(crime);
    
    // Format time
    const timeInfo = formatCrimeTime(crime.reportDatetime);
    
    // Calculate distance from current time
    const timeAgo = getTimeAgo(crime.reportDatetime);
    
    // Render crime type tags
    const offenseTypesHtml = crimeInfo.types && crimeInfo.types.length > 0 
        ? `<div class="offense-types">
             ${crimeInfo.types.slice(0, 3).map(type => 
                 `<span class="offense-tag">${escapeHtml(type)}</span>`
             ).join('')}
             ${crimeInfo.types.length > 3 ? `<span class="offense-tag more">+${crimeInfo.types.length - 3} more</span>` : ''}
           </div>`
        : '';
    
    const hasExplicitLocation = crime.description && crime.description !== 'UNKNOWN' && crime.description !== '-';
    const locationText = hasExplicitLocation
        ? crime.description
        : (crime.neighborhood && crime.neighborhood !== '-' ? crime.neighborhood : 'Unknown location');
    const neighborhoodText = hasExplicitLocation
        ? (crime.neighborhood && crime.neighborhood !== '-' ? crime.neighborhood : '')
        : '';
    const precinctText = crime.precinct && crime.precinct !== '-' && crime.precinct !== '-1.0'
        ? `${crime.precinct} Precinct`
        : 'Unknown Precinct';
    const beatText = crime.beat && crime.beat !== '-' ? crime.beat : 'N/A';
    const sectorText = crime.sector && crime.sector !== '-' ? crime.sector : 'N/A';
    const latValue = Number(crime.latitude);
    const lngValue = Number(crime.longitude);

    card.innerHTML = `
        <div class="crime-card-header">
            <div class="crime-icon ${escapeHtml(crimeInfo.severity)}">
                ${crimeInfo.icon}
            </div>
            <div class="crime-header-info">
                <h4 class="crime-title">${escapeHtml(crimeInfo.title)}</h4>
                <span class="crime-time">${escapeHtml(timeAgo)}</span>
            </div>
            <span class="severity-badge ${escapeHtml(crimeInfo.severity)}">${escapeHtml(crimeInfo.severityLabel)}</span>
        </div>
        
        ${offenseTypesHtml}
        
        <div class="crime-card-body">
            <div class="crime-detail">
                <span class="detail-icon">📍</span>
                <div class="detail-content">
                    <span class="detail-label">Location</span>
                    <span class="detail-value">
                        ${escapeHtml(locationText)}
                    </span>
                    <span class="detail-sub">${escapeHtml(neighborhoodText)}</span>
                </div>
            </div>
            
            <div class="crime-detail">
                <span class="detail-icon">📅</span>
                <div class="detail-content">
                    <span class="detail-label">Date & Time</span>
                    <span class="detail-value">${escapeHtml(timeInfo.date || 'Unknown date')}</span>
                    <span class="detail-sub">${escapeHtml(timeInfo.time || '')}</span>
                </div>
            </div>
            
            <div class="crime-detail">
                <span class="detail-icon">🏢</span>
                <div class="detail-content">
                    <span class="detail-label">Area</span>
                    <span class="detail-value">${escapeHtml(precinctText)}</span>
                    <span class="detail-sub">Beat: ${escapeHtml(beatText)} | Sector: ${escapeHtml(sectorText)}</span>
                </div>
            </div>
            
            <div class="crime-detail">
                <span class="detail-icon">🔢</span>
                <div class="detail-content">
                    <span class="detail-label">Report Number</span>
                    <span class="detail-value report-number">${escapeHtml(crime.reportNumber || 'N/A')}</span>
                </div>
            </div>
        </div>
        
        <div class="crime-card-footer">
            <button class="card-action-btn view-on-map" data-lat="${Number.isFinite(latValue) ? latValue : ""}" data-lng="${Number.isFinite(lngValue) ? lngValue : ""}">
                <span>📍</span> View on Map
            </button>
            <button class="card-action-btn details-btn">
                <span>ℹ️</span> Details
            </button>
        </div>
    `;
    
    // Add hover effect - highlight corresponding map marker
    card.addEventListener('mouseenter', () => {
        highlightMarker(index);
    });
    
    card.addEventListener('mouseleave', () => {
        unhighlightMarker(index);
    });
    
    // Click card - jump to map location
    card.addEventListener('click', (e) => {
        if (!e.target.closest('.card-action-btn')) {
            centerMapOnCrime(crime.latitude, crime.longitude);
        }
    });
    
    // "View on Map" button
    const viewMapBtn = card.querySelector('.view-on-map');
    viewMapBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        centerMapOnCrime(crime.latitude, crime.longitude, 17); // Higher zoom level
    });
    
    // "Details" button
    const detailsBtn = card.querySelector('.details-btn');
    detailsBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        showCrimeDetails(crime);
    });
    
    return card;
}

// =============================
// Render Sidebar - Beautiful Card Mode
// =============================
export function renderCrimeList(crimes, append = false, totalOverride = null) {
    crimes = Array.isArray(crimes) ? crimes : [];
    console.log("🎨 renderCrimeList called with", crimes.length, "crimes, append:", append);
    
    const container = document.querySelector(".alert-list");
    if (!container) {
        console.error("❌ .alert-list container not found!");
        return;
    }

    if (crimes.length === 0 && !append) {
        container.innerHTML = `
            <div class="empty-state">
                <div class="empty-icon">🔍</div>
                <h3>No incidents found</h3>
                <p>Try adjusting the map view or time range</p>
            </div>
        `;
        return;
    }

    // If not append mode, clear and create header
    if (!append) {
        const totalCount = totalOverride ?? currentTotalCount ?? crimes.length;
        container.innerHTML = `
            <div class="crime-list-header">
                <h3>Recent Incidents</h3>
                <span class="incident-count">${totalCount} found</span>
            </div>
        `;
    } else {
        // Update count
        const header = container.querySelector('.crime-list-header');
        if (header) {
            const currentCount = currentTotalCount || parseInt(header.querySelector('.incident-count').textContent) || 0;
            header.querySelector('.incident-count').textContent = `${currentCount} found`;
        }
        
        // Remove old "Load More" button
        const oldLoadMore = container.querySelector('.load-more-container');
        if (oldLoadMore) {
            oldLoadMore.remove();
        }
    }

    // Display all passed crimes
    const startIndex = append ? crimeMarkers.length : 0;
    
    crimes.forEach((c, idx) => {
        const globalIndex = startIndex + idx;
        if (idx === 0) {
            console.log("🎨 First crime data:", c);
            console.log("🎨 Keys:", Object.keys(c));
        }
        const card = createCrimeCard(c, globalIndex);
        
        if (idx === 0) {
            console.log("🎨 First card created");
            console.log("🎨 Card element:", card);
            console.log("🎨 Card className:", card.className);
            console.log("🎨 Card offsetHeight (before append):", card.offsetHeight);
            console.log("🎨 Card innerHTML length:", card.innerHTML.length);
        }
        
        container.appendChild(card);
        
        if (idx === 0) {
            console.log("🎨 Card offsetHeight (after append):", card.offsetHeight);
            console.log("🎨 Card in DOM?", document.contains(card));
        }
    });
    
    // Show total crime count, no more Load More button
    const loadMoreDiv = document.createElement("div");
    loadMoreDiv.className = "load-more-container";
    loadMoreDiv.innerHTML = `
        <div class="total-crimes-info">
            <span>📊 Total: ${currentTotalCount} incidents displayed</span>
        </div>
    `;
    container.appendChild(loadMoreDiv);
    
    console.log(`✅ Displayed ${crimes.length} cards`);
}

// =============================
// Render Markers
// =============================
export function addCrimeMarkers(crimes, append = false) {
    crimes = Array.isArray(crimes) ? crimes : [];
    console.log("🔍 addCrimeMarkers called with", crimes.length, "crimes, append:", append);
    
    if (!window.map) {
        console.error("❌ window.map is not available");
        return;
    }
    
    if (!(window.map instanceof google.maps.Map)) {
        console.error("❌ window.map is not a valid Google Maps instance");
        return;
    }

    // If not append mode, clear old markers
    if (!append) {
    crimeMarkers.forEach(m => m.setMap(null));
    crimeMarkers = [];
    }

    crimes.forEach((c, idx) => {
        if (c.latitude == null || c.longitude == null) {
            console.warn(`⚠️ Crime ${idx} missing coordinates`);
            return;
        }
        
        try {
            const marker = new google.maps.Marker({
                position: { lat: c.latitude, lng: c.longitude },
                map: window.map,
                icon: {
                    path: google.maps.SymbolPath.CIRCLE,
                    scale: 6,
                    fillColor: "#B8860B",
                    fillOpacity: 0.8,
                    strokeColor: "#8B6914",
                    strokeWeight: 1.5
                }
            });

            const markerTime = formatCrimeTime(c.reportDatetime);
            const offenseLabel = c.offenseType
                || (Array.isArray(c.offenseTypes) && c.offenseTypes[0])
                || c.crimeType
                || 'Crime';
            const infoWindow = new google.maps.InfoWindow({
                content: `
                    <div class="marker-info">
                        <h4>${escapeHtml(offenseLabel)}</h4>
                        <p>${escapeHtml(markerTime.date || '')} ${escapeHtml(markerTime.time || '')}</p>
                    </div>
                `
            });

            marker.addListener('mouseover', () => {
                infoWindow.open({
                    anchor: marker,
                    map: window.map,
                    shouldFocus: false
                });
            });

            marker.addListener('mouseout', () => {
                infoWindow.close();
            });

            crimeMarkers.push(marker);
        } catch (error) {
            console.error(`❌ Error creating marker ${idx}:`, error);
        }
    });
    
    console.log("✅ Total markers on map:", crimeMarkers.length);
}

// =============================
// Load More Button Handler
// =============================
window.loadMoreCrimesHandler = async function() {
    console.log("📥 Loading more crimes...");

    const newCrimes = await loadMoreCrimes();

    if (newCrimes.length > 0) {
        // Append to list
        renderCrimeList(newCrimes, true);
        // Append markers to map (don't recreate all markers)
        addCrimeMarkers(newCrimes, true);
        console.log("✅ Added", newCrimes.length, "more crimes");
    } else {
        console.warn("⚠️ No more crimes to load");
        // Update button state
        renderCrimeList([], true);
    }
};

console.log("crime.js loaded.");
