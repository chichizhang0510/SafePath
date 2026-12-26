package com.safepathjdbc.service;

import com.safepathjdbc.config.AppConfig;
import com.safepathjdbc.dto.TaskStatusResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the Python segment-risk clustering script as a background job.
 * Thread-safe admission control; bounded status history; clean shutdown.
 */
public class RiskScoreUpdateServiceJdbc {

    private static final Logger log = LoggerFactory.getLogger(RiskScoreUpdateServiceJdbc.class);
    private static final int MAX_STATUS_ENTRIES = 50;

    private final ConcurrentMap<String, TaskStatusResponse> taskStatusMap = new ConcurrentHashMap<>();
    private final Deque<String> taskOrder = new ArrayDeque<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "risk-score-update");
        t.setDaemon(true);
        return t;
    });

    private volatile LocalDateTime lastSuccessfulUpdateTime;
    private volatile Process currentProcess;

    public String triggerUpdate() {
        if (!running.compareAndSet(false, true)) {
            return null;
        }
        try {
            return enqueueLocked();
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    public String triggerUpdateForce() {
        // Force still refuses concurrent execution to avoid dual writers on street_segment_risk
        return triggerUpdate();
    }

    private String enqueueLocked() {
        String taskId = UUID.randomUUID().toString();
        TaskStatusResponse status = new TaskStatusResponse(taskId, TaskStatusResponse.TaskStatus.PENDING);
        status.setMessage("Task created, waiting to be executed...");
        status.setProgress(0);
        taskStatusMap.put(taskId, status);
        synchronized (taskOrder) {
            taskOrder.addLast(taskId);
            while (taskOrder.size() > MAX_STATUS_ENTRIES) {
                String old = taskOrder.removeFirst();
                taskStatusMap.remove(old);
            }
        }
        executor.submit(() -> executeUpdate(taskId));
        return taskId;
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
        synchronized (taskOrder) {
            String latest = taskOrder.peekLast();
            return latest == null ? null : taskStatusMap.get(latest);
        }
    }

    public void shutdown() {
        Process p = currentProcess;
        if (p != null) {
            p.destroyForcibly();
        }
        executor.shutdownNow();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void executeUpdate(String taskId) {
        TaskStatusResponse status = taskStatusMap.get(taskId);
        if (status == null) {
            running.set(false);
            return;
        }

        status.setStatus(TaskStatusResponse.TaskStatus.RUNNING);
        status.setMessage("Executing Python script...");
        status.setProgress(10);
        status.setStartTime(LocalDateTime.now());

        try {
            AppConfig cfg = AppConfig.get();
            String python = cfg.get("safepath.risk.python", "python3");
            String scriptPath = resolveScriptPath(cfg.get("safepath.risk.script",
                "data-process-insert/segment_risk_clustering.py"));

            File script = new File(scriptPath);
            if (!script.isFile()) {
                fail(status, "Risk script not found: " + script.getAbsolutePath());
                return;
            }

            ProcessBuilder pb = new ProcessBuilder(python, script.getAbsolutePath());
            File projectRoot = new File(System.getProperty("user.dir"));
            if (projectRoot.isDirectory()) {
                pb.directory(projectRoot);
            }
            pb.environment().put("PYTHONUNBUFFERED", "1");
            pb.redirectErrorStream(true);

            Process process = pb.start();
            currentProcess = process;

            StringBuilder output = new StringBuilder();
            int progress = 10;
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                    if (progress < 90) {
                        progress += 5;
                        status.setProgress(progress);
                        status.setMessage("Processing: " + truncate(line, 200));
                    }
                }
            }

            int exitCode = process.waitFor();
            if (exitCode == 0) {
                status.setStatus(TaskStatusResponse.TaskStatus.COMPLETED);
                status.setMessage("Risk score update completed");
                status.setProgress(100);
                status.setEndTime(LocalDateTime.now());
                lastSuccessfulUpdateTime = LocalDateTime.now();
            } else {
                fail(status, "Script exit code " + exitCode + ": " + truncate(output.toString(), 2000));
            }
        } catch (Exception e) {
            log.error("Risk score update failed", e);
            fail(status, e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            currentProcess = null;
            running.set(false);
        }
    }

    private static void fail(TaskStatusResponse status, String message) {
        status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
        status.setMessage("Execution failed");
        status.setErrorMessage(message);
        status.setEndTime(LocalDateTime.now());
    }

    private static String resolveScriptPath(String relativeOrAbsolute) {
        File asIs = new File(relativeOrAbsolute);
        if (asIs.isAbsolute()) {
            return asIs.getAbsolutePath();
        }
        return new File(System.getProperty("user.dir"), relativeOrAbsolute).getAbsolutePath();
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
