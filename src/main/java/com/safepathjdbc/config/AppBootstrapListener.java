package com.safepathjdbc.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Boots the shared application context (pool, schema, services) and tears it down cleanly.
 */
@WebListener
public class AppBootstrapListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(AppBootstrapListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        log.info("SafePath bootstrap starting...");
        AppContext.bootstrap(sce.getServletContext());
        log.info("SafePath bootstrap complete");
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        try {
            Object attr = sce.getServletContext().getAttribute(AppContext.ATTR);
            if (attr instanceof AppContext ctx) {
                ctx.shutdown();
            }
        } catch (Exception e) {
            log.warn("Error during AppContext shutdown: {}", e.getMessage());
        }
        log.info("SafePath shutdown complete");
    }
}
