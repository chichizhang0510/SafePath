<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %> <%@
taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>SafePath - Home</title>
    <link rel="stylesheet" href="style.css?v=21.0" />
    <meta
      http-equiv="Cache-Control"
      content="no-cache, no-store, must-revalidate"
    />
    <meta http-equiv="Pragma" content="no-cache" />
    <meta http-equiv="Expires" content="0" />
  </head>
  <body>
    <!-- Header -->
    <header class="header">
      <input
        type="text"
        id="location-input"
        class="search-input"
        placeholder="Type your location ....."
      />

      <div class="auth-buttons">
        <button>login</button>
        <button>register</button>
        <span class="logo">SafePath<span class="logo-icon">🛡️</span></span>
      </div>
    </header>

    <!-- Main layout -->
    <div class="main">
      <!-- Left side -->
      <div class="sidebar">
        <div class="filters">
          <div class="filter-group">
            <label for="distance-filter">Distance:</label>
            <select id="distance-filter">
              <option value="500">500m</option>
              <option value="1000" selected>1km</option>
              <option value="2000">2km</option>
              <option value="5000">5km</option>
              <option value="10000">10km</option>
              <option value="15000">15km</option>
              <option value="20000">20km</option>
              <option value="30000">30km</option>
            </select>
          </div>

          <div class="filter-group">
            <label for="time-filter">Time Range:</label>
            <select id="time-filter">
              <option value="24">Last 24 hours</option>
              <option value="168" selected>Last 7 days</option>
              <option value="720">Last 30 days</option>
              <option value="2160">Last 90 days</option>
              <option value="4320">Last 180 days</option>
            </select>
          </div>
        </div>

        <input
          type="text"
          class="search-destination"
          placeholder="where you want to go ......"
        />
        <div id="route-mode-tabs" class="route-mode-tabs" hidden role="tablist" aria-label="Route ranking">
          <button type="button" class="route-mode-tab" data-mode="fastest" role="tab" aria-selected="false">Fastest</button>
          <button type="button" class="route-mode-tab active" data-mode="safest" role="tab" aria-selected="true">Safest</button>
          <button type="button" class="route-mode-tab" data-mode="balanced" role="tab" aria-selected="false">Balanced</button>
        </div>
        <div id="route-details" class="route-details"></div>

        <section id="safe-arrival-panel" class="safe-arrival-panel" aria-labelledby="safe-arrival-title">
          <div class="safe-arrival-header">
            <h3 id="safe-arrival-title">Safe Arrival</h3>
            <span id="safe-arrival-status" class="safe-arrival-status">No active trip</span>
          </div>
          <p id="safe-arrival-eta" class="safe-arrival-eta">Plan a route to start Safe Arrival.</p>
          <label class="safe-arrival-label" for="safe-arrival-contact">Trusted contact</label>
          <input
            type="text"
            id="safe-arrival-contact"
            class="safe-arrival-contact"
            maxlength="120"
            placeholder="Name or label"
          />
          <div class="safe-arrival-timer-row">
            <span class="safe-arrival-timer-label">Elapsed</span>
            <span id="safe-arrival-timer" class="safe-arrival-timer">00:00</span>
          </div>
          <div class="safe-arrival-share-row">
            <span id="safe-arrival-share" class="safe-arrival-share"></span>
            <button type="button" id="safe-arrival-copy" class="safe-arrival-btn secondary" disabled>Copy link</button>
          </div>
          <div class="safe-arrival-actions">
            <button type="button" id="safe-arrival-start" class="safe-arrival-btn primary" disabled>Start trip</button>
            <button type="button" id="safe-arrival-checkin" class="safe-arrival-btn secondary" disabled>Check in</button>
            <button type="button" id="safe-arrival-sos" class="safe-arrival-btn danger" disabled>SOS</button>
          </div>
          <p id="safe-arrival-message" class="safe-arrival-message"></p>
        </section>

        <div class="alert-list"></div>
      </div>

      <!-- Right side map -->
      <div class="map-area">
        <div id="map"></div>
      </div>
    </div>

    <!-- Floating button -->
    <button class="floating-btn" id="etl-btn">+</button>

    <!-- ETL Modal -->
    <div class="etl-modal" id="etl-modal">
      <div class="etl-modal-content">
        <div class="etl-modal-header">
          <h3>Data Upload</h3>
          <button class="etl-close-btn" id="etl-close-btn">&times;</button>
        </div>
        <div class="etl-modal-body" id="etl-modal-body">
          <!-- Initial options view -->
          <div class="etl-options" id="etl-options">
            <button class="etl-option-btn" data-type="spd-crime">
              <div class="etl-option-icon">📊</div>
              <div class="etl-option-text">
                <h4>Historical Crime Data</h4>
                <p>Upload SPD historical crime records CSV file</p>
              </div>
            </button>
            <button class="etl-option-btn" data-type="realtime-911">
              <div class="etl-option-icon">🚨</div>
              <div class="etl-option-text">
                <h4>Real-Time 911 Data</h4>
                <p>Upload Seattle real-time fire 911 data CSV file</p>
              </div>
            </button>
          </div>

          <!-- Upload view -->
          <div class="etl-upload" id="etl-upload" style="display: none">
            <div class="etl-upload-header">
              <button class="etl-back-btn" id="etl-back-btn">← Back</button>
              <h4 id="etl-upload-title">Upload File</h4>
            </div>
            <div class="etl-file-drop" id="etl-file-drop">
              <input
                type="file"
                id="etl-file-input"
                accept=".csv"
                style="display: none"
              />
              <div class="etl-file-drop-content">
                <div class="etl-file-icon">📁</div>
                <p>Drag and drop file here or click to select</p>
                <p class="etl-file-hint">Supports CSV format files</p>
              </div>
            </div>
            <div class="etl-file-info" id="etl-file-info" style="display: none">
              <div class="etl-file-name" id="etl-file-name"></div>
              <div class="etl-file-size" id="etl-file-size"></div>
            </div>
            <button class="etl-upload-btn" id="etl-upload-btn" disabled>
              Start Upload
            </button>
          </div>

          <!-- Loading view -->
          <div class="etl-loading" id="etl-loading" style="display: none">
            <div class="etl-spinner"></div>
            <p>Processing data, please wait...</p>
            <p class="etl-loading-hint">This may take a few minutes</p>
          </div>

          <!-- Result view -->
          <div class="etl-result" id="etl-result" style="display: none">
            <div class="etl-result-icon" id="etl-result-icon">✅</div>
            <h4 id="etl-result-title">Upload Successful</h4>
            <div class="etl-result-stats" id="etl-result-stats"></div>
            <button class="etl-done-btn" id="etl-done-btn">Done</button>
          </div>
        </div>
      </div>
    </div>
  </body>

  <!-- Expose backend context path to front-end JS -->
  <script>
    window.APP_CONTEXT = '<c:out value="${pageContext.request.contextPath}" />';
  </script>

  <!-- Load map.js, crime.js and etl.js with version number to force refresh -->
  <script
    type="module"
    src="${pageContext.request.contextPath}/js/map.js?v=20.0"
  ></script>
  <script
    type="module"
    src="${pageContext.request.contextPath}/js/crime.js?v=20.0"
  ></script>
  <script
    type="module"
    src="${pageContext.request.contextPath}/js/etl.js?v=5.0"
  ></script>

  <!-- Google Maps loading; manually initialize to ensure modules are loaded -->
  <script>
    // Wait for modules and Google Maps API to load before initializing the map
    let mapsApiLoaded = false;
    let modulesLoaded = false;

    function tryInitMap() {
      if (
        mapsApiLoaded &&
        modulesLoaded &&
        window.initMap &&
        typeof window.initMap === "function"
      ) {
        console.log("Initializing map...");
        window.initMap();
      }
    }

    // Load Google Maps API
    function loadGoogleMaps() {
      const script = document.createElement("script");
      script.src =
        "https://maps.googleapis.com/maps/api/js?key=YOUR_API_KEY&libraries=places";
      script.async = true;
      script.defer = true;
      script.onload = function () {
        console.log("Google Maps API loaded");
        mapsApiLoaded = true;
        tryInitMap();
      };
      script.onerror = function () {
        console.error("Failed to load Google Maps API");
      };
      document.head.appendChild(script);
    }

    // Listen for modules being loaded (check existence of window.initMap)
    function checkModulesLoaded() {
      if (window.initMap && typeof window.initMap === "function") {
        console.log("Modules loaded");
        modulesLoaded = true;
        tryInitMap();
      } else {
        // If not loaded yet, wait and try again
        setTimeout(checkModulesLoaded, 50);
      }
    }

    // Start checking module load status
    checkModulesLoaded();

    // Load Google Maps after DOM is ready
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", loadGoogleMaps);
    } else {
      loadGoogleMaps();
    }
  </script>
</html>
