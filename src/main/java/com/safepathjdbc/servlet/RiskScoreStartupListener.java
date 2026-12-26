package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppConfig;
import com.safepathjdbc.config.DataSourceProvider;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.util.DatabaseInitializer;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Initializes schema on startup. Optionally triggers risk ETL when configured.
 */
@WebListener
public class RiskScoreStartupListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(RiskScoreStartupListener.class);

    private RiskScoreUpdateServiceJdbc service;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        log.info("SafePath starting");
        try {
            AppConfig.get().assertAdminKeyConfiguredIfProduction();
            DatabaseInitializer.initializeIfNeeded();

            boolean updateOnStartup = AppConfig.get().getBoolean("safepath.risk.update-on-startup", false);
            if (updateOnStartup) {
                service = new RiskScoreUpdateServiceJdbc();
                sce.getServletContext().setAttribute(RiskScoreUpdateServiceJdbc.class.getName(), service);
                String taskId = service.triggerUpdate();
                log.info("Startup risk score update triggered taskId={}", taskId);
            } else {
                log.info("Startup risk score update skipped (safepath.risk.update-on-startup=false)");
            }
        } catch (Exception e) {
            log.error("Startup initialization failed: {}", e.getMessage(), e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        Object attr = sce.getServletContext().getAttribute(RiskScoreUpdateServiceJdbc.class.getName());
        if (attr instanceof RiskScoreUpdateServiceJdbc svc) {
            svc.shutdown();
        }
        if (service != null) {
            service.shutdown();
        }
        DataSourceProvider.shutdown();
        log.info("SafePath stopped");
    }
}
