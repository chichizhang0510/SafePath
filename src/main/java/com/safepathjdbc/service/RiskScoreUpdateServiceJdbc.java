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
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the Python segment-risk clustering script as a bounded background job.
 * Single shared instance via {@link com.safepathjdbc.config.AppContext}.
 */
public class RiskScoreUpdateServiceJdbc {

    private static final Logger log = LoggerFactory.getLogger(RiskScoreUpdateServiceJdbc.class);
    private static final int MAX_RETAINED_TASKS = 50;

    private final ConcurrentMap<String, TaskStatusResponse> taskStatusMap = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "safepath-risk-score");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    private final AppConfig config;
    private final Runnable onSuccessRefresh;
    private volatile LocalDateTime lastSuccessfulUpdateTime;

    public RiskScoreUpdateServiceJdbc(AppConfig config, Runnable onSuccessRefresh) {
        this.config = config;
        this.onSuccessRefresh = onSuccessRefresh == null ? () -> {} : onSuccessRefresh;
    }

    public String triggerUpdate() {
        if (hasRunningTask()) {
            return null;
        }
        return enqueue();
    }

    public String triggerUpdateForce() {
        return enqueue();
    }

    private String enqueue() {
        if (shuttingDown.get()) {
            return null;
        }
        pruneOldTasks();
        String taskId = UUID.randomUUID().toString();
        TaskStatusResponse status = new TaskStatusResponse(taskId, TaskStatusResponse.TaskStatus.PENDING);
        status.setMessage("Task created, waiting to be executed...");
        status.setProgress(0);
        taskStatusMap.put(taskId, status);
        executor.submit(() -> executeUpdate(taskId));
        return taskId;
    }

    public boolean hasRunningTask() {
        return taskStatusMap.values().stream().anyMatch(t ->
            t.getStatus() == TaskStatusResponse.TaskStatus.PENDING ||
                t.getStatus() == TaskStatusResponse.TaskStatus.RUNNING
        );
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
        shuttingDown.set(true);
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
            return;
        }

        status.setStatus(TaskStatusResponse.TaskStatus.RUNNING);
        status.setMessage("Executing Python script...");
        status.setProgress(10);
        status.setStartTime(LocalDateTime.now());

        Process process = null;
        try {
            String scriptPath = resolveScriptPath();
            ProcessBuilder pb = new ProcessBuilder(config.pythonExecutable(), scriptPath);
            File projectRoot = new File(System.getProperty("user.dir"));
            if (projectRoot.isDirectory()) {
                pb.directory(projectRoot);
            }
            pb.environment().put("PYTHONUNBUFFERED", "1");
            pb.redirectErrorStream(true);

            process = pb.start();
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

            boolean finished = process.waitFor(config.riskProcessTimeoutSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
                status.setMessage("Script timed out after " + config.riskProcessTimeoutSeconds() + "s");
                status.setErrorMessage("timeout");
                status.setEndTime(LocalDateTime.now());
                return;
            }

            int exitCode = process.exitValue();
            if (exitCode == 0) {
                status.setStatus(TaskStatusResponse.TaskStatus.COMPLETED);
                status.setMessage("Risk score update completed!");
                status.setProgress(100);
                status.setEndTime(LocalDateTime.now());
                lastSuccessfulUpdateTime = LocalDateTime.now();
                try {
                    onSuccessRefresh.run();
                } catch (Exception refreshEx) {
                    log.warn("Post-ETL index refresh failed: {}", refreshEx.getMessage());
                }
            } else {
                status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
                status.setMessage("Script execution failed, exit code: " + exitCode);
                status.setErrorMessage(truncate(output.toString(), 4000));
                status.setEndTime(LocalDateTime.now());
            }
        } catch (Exception e) {
            log.error("Risk score update failed", e);
            status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
            status.setMessage("Execution error");
            status.setErrorMessage(e.getClass().getSimpleName());
            status.setEndTime(LocalDateTime.now());
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private String resolveScriptPath() {
        File projectRoot = new File(System.getProperty("user.dir"));
        return new File(projectRoot, config.riskScriptRelativePath()).getAbsolutePath();
    }

    private void pruneOldTasks() {
        if (taskStatusMap.size() < MAX_RETAINED_TASKS) {
            return;
        }
        Iterator<Map.Entry<String, TaskStatusResponse>> it = taskStatusMap.entrySet().iterator();
        while (it.hasNext() && taskStatusMap.size() >= MAX_RETAINED_TASKS) {
            Map.Entry<String, TaskStatusResponse> e = it.next();
            TaskStatusResponse.TaskStatus s = e.getValue().getStatus();
            if (s == TaskStatusResponse.TaskStatus.COMPLETED || s == TaskStatusResponse.TaskStatus.FAILED) {
                it.remove();
            }
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
