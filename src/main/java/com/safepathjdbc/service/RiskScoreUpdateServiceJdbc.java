package com.safepathjdbc.service;

import com.safepathjdbc.dao.StreetSegmentRiskDao;
import com.safepathjdbc.dto.TaskStatusResponse;
import com.safepathjdbc.util.AppConfig;
import com.safepathjdbc.util.SpatialSegmentIndex;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Asynchronous risk-score ETL runner. One job at a time, with timeout,
 * sanitized process arguments, and a fallback that keeps the last scores.
 */
public class RiskScoreUpdateServiceJdbc {
    private static final Logger LOG = Logger.getLogger(RiskScoreUpdateServiceJdbc.class.getName());
    private static final RiskScoreUpdateServiceJdbc INSTANCE = new RiskScoreUpdateServiceJdbc();

    private final ConcurrentMap<String, TaskStatusResponse> taskStatusMap = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "risk-score-etl");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<Process> currentProcess = new AtomicReference<>();

    private volatile LocalDateTime lastSuccessfulUpdateTime = null;

    public static RiskScoreUpdateServiceJdbc getInstance() {
        return INSTANCE;
    }

    public String triggerUpdate() {
        if (!running.compareAndSet(false, true)) {
            return null;
        }
        return enqueue();
    }

    public String triggerUpdateForce() {
        if (!running.compareAndSet(false, true)) {
            return null;
        }
        return enqueue();
    }

    public boolean hasRunningTask() {
        return running.get();
    }

    public LocalDateTime getLastSuccessfulUpdateTime() {
        return lastSuccessfulUpdateTime;
    }

    public TaskStatusResponse getTaskStatus(String taskId) {
        return taskStatusMap.get(taskId);
    }

    public TaskStatusResponse getLatestTaskStatus() {
        return taskStatusMap.values().stream()
            .max((a, b) -> {
                if (a.getStartTime() == null && b.getStartTime() == null) return 0;
                if (a.getStartTime() == null) return -1;
                if (b.getStartTime() == null) return 1;
                return a.getStartTime().compareTo(b.getStartTime());
            })
            .orElse(null);
    }

    public void shutdown() {
        Process process = currentProcess.getAndSet(null);
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
        }
        executor.shutdownNow();
        running.set(false);
    }

    private String enqueue() {
        trimHistory();
        String taskId = UUID.randomUUID().toString();
        TaskStatusResponse status = new TaskStatusResponse(taskId, TaskStatusResponse.TaskStatus.PENDING);
        status.setMessage("Task created, waiting to be executed...");
        status.setProgress(0);
        taskStatusMap.put(taskId, status);
        executor.submit(() -> executeUpdate(taskId));
        return taskId;
    }

    private void executeUpdate(String taskId) {
        TaskStatusResponse status = taskStatusMap.get(taskId);
        if (status == null) {
            running.set(false);
            return;
        }

        status.setStatus(TaskStatusResponse.TaskStatus.RUNNING);
        status.setMessage("Executing risk-score update...");
        status.setProgress(10);
        status.setStartTime(LocalDateTime.now());

        Process process = null;
        try {
            File script = resolveScript();
            if (!script.isFile()) {
                fail(status, "Risk-score script is not available; keeping previous scores.");
                return;
            }

            String python = resolvePython();
            ProcessBuilder pb = new ProcessBuilder(python, script.getAbsolutePath());
            File projectRoot = script.getParentFile() != null ? script.getParentFile().getParentFile() : new File(".");
            if (projectRoot.isDirectory()) {
                pb.directory(projectRoot);
            }
            pb.redirectErrorStream(true);
            applyDbEnvironment(pb.environment());
            pb.environment().put("PYTHONUNBUFFERED", "1");

            process = pb.start();
            currentProcess.set(process);

            StringBuilder output = new StringBuilder();
            Thread reader = startOutputReader(process, status, output);

            boolean finished = process.waitFor(AppConfig.etlTimeoutSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                reader.join(2000);
                fail(status, "Risk-score update timed out; keeping previous scores.");
                return;
            }
            reader.join(2000);

            int exitCode = process.exitValue();
            if (exitCode == 0) {
                status.setStatus(TaskStatusResponse.TaskStatus.COMPLETED);
                status.setMessage("Risk score update completed.");
                status.setProgress(100);
                status.setEndTime(LocalDateTime.now());
                lastSuccessfulUpdateTime = LocalDateTime.now();
                SpatialSegmentIndex.invalidate();
                try {
                    SpatialSegmentIndex.reload(new StreetSegmentRiskDao());
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Spatial index refresh after ETL failed", e);
                }
            } else {
                fail(status, "Risk-score update failed; keeping previous scores.");
                LOG.warning("ETL exit code " + exitCode + " output=" + truncate(output.toString(), 2000));
            }
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Risk-score update error", e);
            fail(status, "Risk-score update failed; keeping previous scores.");
        } finally {
            currentProcess.compareAndSet(process, null);
            running.set(false);
        }
    }

    private Thread startOutputReader(Process process, TaskStatusResponse status, StringBuilder output) {
        Thread reader = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                int progress = 10;
                while ((line = br.readLine()) != null) {
                    if (output.length() < 8000) {
                        output.append(line).append('\n');
                    }
                    if (progress < 90) {
                        progress += 5;
                        status.setProgress(progress);
                    }
                    status.setMessage("Risk-score update is running.");
                }
            } catch (Exception e) {
                LOG.log(Level.FINE, "ETL output reader stopped", e);
            }
        }, "risk-score-etl-output");
        reader.setDaemon(true);
        reader.start();
        return reader;
    }

    private void applyDbEnvironment(Map<String, String> env) {
        String url = AppConfig.jdbcUrl();
        env.put("JDBC_URL", url);
        if (AppConfig.jdbcUsername() != null) {
            env.put("JDBC_USERNAME", AppConfig.jdbcUsername());
            env.put("DB_USER", AppConfig.jdbcUsername());
        }
        env.put("JDBC_PASSWORD", AppConfig.jdbcPassword());
        env.put("DB_PASSWORD", AppConfig.jdbcPassword());
        ParsedJdbc parsed = ParsedJdbc.from(url);
        env.put("DB_HOST", parsed.host);
        env.put("DB_PORT", parsed.port);
        env.put("DB_NAME", parsed.database);
    }

    private File resolveScript() {
        String relative = AppConfig.etlScriptRelativePath();
        File cwd = new File(System.getProperty("user.dir"));
        File script = new File(cwd, relative);
        if (script.isFile()) {
            return script;
        }
        File parent = cwd.getParentFile();
        if (parent != null) {
            File alt = new File(parent, relative);
            if (alt.isFile()) {
                return alt;
            }
        }
        return script;
    }

    private String resolvePython() {
        String configured = AppConfig.pythonExecutable();
        if (configured != null && !configured.isBlank() && isSafeExecutable(configured)) {
            return configured;
        }
        return "python3";
    }

    private static boolean isSafeExecutable(String value) {
        return value.matches("[A-Za-z0-9._/\\\\:-]+");
    }

    private void fail(TaskStatusResponse status, String message) {
        status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
        status.setMessage(message);
        status.setErrorMessage(message);
        status.setEndTime(LocalDateTime.now());
    }

    private void trimHistory() {
        if (taskStatusMap.size() <= 50) {
            return;
        }
        taskStatusMap.entrySet().removeIf(e -> {
            TaskStatusResponse.TaskStatus s = e.getValue().getStatus();
            return s == TaskStatusResponse.TaskStatus.COMPLETED || s == TaskStatusResponse.TaskStatus.FAILED;
        });
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public static final class ParsedJdbc {
        public final String host;
        public final String port;
        public final String database;

        ParsedJdbc(String host, String port, String database) {
            this.host = host;
            this.port = port;
            this.database = database;
        }

        public static ParsedJdbc from(String url) {
            String host = "localhost";
            String port = "3306";
            String database = "SafePath";
            if (url == null) {
                return new ParsedJdbc(host, port, database);
            }
            try {
                String rest = url;
                int scheme = rest.indexOf("://");
                if (scheme >= 0) {
                    rest = rest.substring(scheme + 3);
                }
                int slash = rest.indexOf('/');
                String hostPort = slash >= 0 ? rest.substring(0, slash) : rest;
                String dbPart = slash >= 0 ? rest.substring(slash + 1) : "";
                int q = dbPart.indexOf('?');
                if (q >= 0) {
                    dbPart = dbPart.substring(0, q);
                }
                if (!dbPart.isBlank()) {
                    database = dbPart;
                }
                int colon = hostPort.indexOf(':');
                if (colon >= 0) {
                    host = hostPort.substring(0, colon);
                    port = hostPort.substring(colon + 1);
                } else if (!hostPort.isBlank()) {
                    host = hostPort;
                }
            } catch (Exception ignored) {
            }
            return new ParsedJdbc(host, port, database);
        }
    }
}
