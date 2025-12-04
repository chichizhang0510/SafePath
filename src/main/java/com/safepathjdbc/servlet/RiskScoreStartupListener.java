package com.safepathjdbc.servlet;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.util.DatabaseInitializer;

/**
 * Trigger risk score ETL script automatically once when the web application starts.
 *
 * This will:
 * 1) Ensure the database schema is initialized.
 * 2) Start a background task that runs the Python ETL to update street_segment_risk.
 */
@WebListener
public class RiskScoreStartupListener implements ServletContextListener {

    private RiskScoreUpdateServiceJdbc service;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        System.out.println("RiskScoreStartupListener: Web application starting, initializing database and triggering risk score update...");
        try {
            // Ensure DB schema exists
            DatabaseInitializer.initializeIfNeeded();

            // Trigger ETL once on startup (in background thread inside service)
            service = new RiskScoreUpdateServiceJdbc();
            String taskId = service.triggerUpdateForce();
            System.out.println("RiskScoreStartupListener: Triggered risk score update taskId=" + taskId);
        } catch (Exception e) {
            System.err.println("RiskScoreStartupListener: Failed to trigger startup risk score update: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        // nothing special; RiskScoreUpdateServiceJdbc uses an ExecutorService
        // which will be cleaned up when the JVM shuts down with Jetty.
    }
}


