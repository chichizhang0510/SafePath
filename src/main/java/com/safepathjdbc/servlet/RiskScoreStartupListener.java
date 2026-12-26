package com.safepathjdbc.servlet;

import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.util.AppConfig;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.DatabaseInitializer;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Initializes schema, starts one shared risk-score job, and schedules refreshes.
 */
@WebListener
public class RiskScoreStartupListener implements ServletContextListener {

    private ScheduledExecutorService scheduler;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            DatabaseInitializer.initializeIfNeeded();
            RiskScoreUpdateServiceJdbc service = RiskScoreUpdateServiceJdbc.getInstance();
            String taskId = service.triggerUpdate();
            System.out.println("RiskScoreStartupListener: Triggered risk score update taskId=" + taskId);

            int hours = Math.max(1, AppConfig.etlScheduleHours());
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "risk-score-scheduler");
                t.setDaemon(true);
                return t;
            });
            scheduler.scheduleAtFixedRate(() -> {
                try {
                    service.triggerUpdate();
                } catch (Exception e) {
                    System.err.println("Scheduled risk-score update failed: " + e.getMessage());
                }
            }, hours, hours, TimeUnit.HOURS);
        } catch (Exception e) {
            System.err.println("RiskScoreStartupListener: Failed to initialize: " + e.getMessage());
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        RiskScoreUpdateServiceJdbc.getInstance().shutdown();
        ConnectionManager.shutdown();
    }
}
