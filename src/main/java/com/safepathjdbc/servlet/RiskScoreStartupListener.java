package com.safepathjdbc.servlet;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

/**
 * @deprecated Replaced by {@link com.safepathjdbc.config.AppBootstrapListener}.
 * Left unregistered (no {@code @WebListener}) to avoid double-bootstrap.
 */
@Deprecated
public class RiskScoreStartupListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        // no-op — see AppBootstrapListener
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        // no-op
    }
}
