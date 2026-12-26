package com.safepathjdbc.config;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dao.CrimeReportDao;
import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dao.UserAlertDao;
import com.safepathjdbc.geo.SegmentRiskIndex;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.service.RouteRiskServiceJdbc;
import com.safepathjdbc.service.SafetyRecommendationServiceJdbc;
import com.safepathjdbc.service.UserService;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.DatabaseInitializer;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.servlet.ServletContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;

/**
 * Application-scoped wiring: one DataSource, shared services, shared risk index.
 */
public final class AppContext {

    public static final String ATTR = "com.safepathjdbc.AppContext";

    private static final Logger log = LoggerFactory.getLogger(AppContext.class);

    private final AppConfig config;
    private final HikariDataSource dataSource;
    private final SegmentRiskIndex segmentRiskIndex;
    private final StreetSegmentRiskDao streetSegmentRiskDao;
    private final AppUserDao appUserDao;
    private final CrimeReportDao crimeReportDao;
    private final UserAlertDao userAlertDao;
    private final RouteRiskServiceJdbc routeRiskService;
    private final SafetyRecommendationServiceJdbc safetyRecommendationService;
    private final RiskScoreUpdateServiceJdbc riskScoreUpdateService;
    private final UserService userService;

    private AppContext(AppConfig config, HikariDataSource dataSource) {
        this.config = config;
        this.dataSource = dataSource;
        this.segmentRiskIndex = new SegmentRiskIndex(config.searchRadiusStatePlane(), config.gridCellSize());
        this.streetSegmentRiskDao = new StreetSegmentRiskDao(dataSource);
        this.appUserDao = new AppUserDao(dataSource);
        this.crimeReportDao = new CrimeReportDao(dataSource);
        this.userAlertDao = new UserAlertDao(dataSource);
        this.routeRiskService = new RouteRiskServiceJdbc(segmentRiskIndex);
        this.safetyRecommendationService = new SafetyRecommendationServiceJdbc(streetSegmentRiskDao);
        this.riskScoreUpdateService = new RiskScoreUpdateServiceJdbc(config, this::refreshRiskIndex);
        this.userService = new UserService(appUserDao);
    }

    public static AppContext bootstrap(ServletContext servletContext) {
        AppConfig config = AppConfig.load();
        HikariDataSource ds = DataSourceFactory.create(config);
        ConnectionManager.bind(ds);

        AppContext ctx = new AppContext(config, ds);
        try {
            DatabaseInitializer.initializeIfNeeded(ds);
            ctx.refreshRiskIndex();
        } catch (Exception e) {
            log.warn("Schema/index bootstrap deferred or failed (DB may be unavailable): {}", e.getMessage());
        }

        if (!config.isAdminTokenConfigured()) {
            log.warn("safepath.admin.token is empty — mutating/admin endpoints are open. Set SAFEPATH_ADMIN_TOKEN in production.");
        }

        servletContext.setAttribute(ATTR, ctx);

        if (config.riskStartupEnabled()) {
            String taskId = ctx.riskScoreUpdateService.triggerUpdate();
            log.info("Startup risk-score update scheduled taskId={}", taskId);
        } else {
            log.info("Startup risk-score update disabled (safepath.risk.startup.enabled=false)");
        }

        return ctx;
    }

    public static AppContext from(ServletContext servletContext) {
        Object attr = servletContext.getAttribute(ATTR);
        if (attr instanceof AppContext ctx) {
            return ctx;
        }
        throw new IllegalStateException("AppContext not initialized — is AppBootstrapListener registered?");
    }

    public void refreshRiskIndex() {
        try {
            var points = streetSegmentRiskDao.loadAllSegmentPoints();
            segmentRiskIndex.rebuild(points);
            log.info("Segment risk index rebuilt with {} points", segmentRiskIndex.size());
        } catch (Exception e) {
            log.warn("Failed to refresh segment risk index: {}", e.getMessage());
        }
    }

    public void shutdown() {
        try {
            riskScoreUpdateService.shutdown();
        } catch (Exception e) {
            log.warn("RiskScoreUpdateService shutdown error: {}", e.getMessage());
        }
        DataSourceFactory.closeQuietly(dataSource);
        ConnectionManager.unbind();
    }

    public AppConfig config() { return config; }
    public DataSource dataSource() { return dataSource; }
    public SegmentRiskIndex segmentRiskIndex() { return segmentRiskIndex; }
    public StreetSegmentRiskDao streetSegmentRiskDao() { return streetSegmentRiskDao; }
    public AppUserDao appUserDao() { return appUserDao; }
    public CrimeReportDao crimeReportDao() { return crimeReportDao; }
    public UserAlertDao userAlertDao() { return userAlertDao; }
    public RouteRiskServiceJdbc routeRiskService() { return routeRiskService; }
    public SafetyRecommendationServiceJdbc safetyRecommendationService() { return safetyRecommendationService; }
    public RiskScoreUpdateServiceJdbc riskScoreUpdateService() { return riskScoreUpdateService; }
    public UserService userService() { return userService; }
}
