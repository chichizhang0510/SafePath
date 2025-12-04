package com.safepathjdbc.service;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.safepathjdbc.dto.TaskStatusResponse;

/**
 * JDBC version of risk score update service: call Python script via ProcessBuilder.
 */
public class RiskScoreUpdateServiceJdbc {

    private final ConcurrentMap<String, TaskStatusResponse> taskStatusMap = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    // 可以根据需要改成从配置文件读取
    private final String pythonExecutable = "python";
    private final String scriptRelativePath = "data-process-insert/segment_risk_clustering.py";

    private volatile LocalDateTime lastSuccessfulUpdateTime = null;

    public String triggerUpdate() {
        // 简单保护：如果已有任务在跑，直接返回 null
        if (hasRunningTask()) {
            return null;
        }
        return triggerUpdateForce();
    }

    public String triggerUpdateForce() {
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

    private void executeUpdate(String taskId) {
        TaskStatusResponse status = taskStatusMap.get(taskId);
        if (status == null) {
            return;
        }

        status.setStatus(TaskStatusResponse.TaskStatus.RUNNING);
        status.setMessage("Executing Python script...");
        status.setProgress(10);
        status.setStartTime(LocalDateTime.now());

        try {
            String scriptPath = resolveScriptPath();

            ProcessBuilder pb = new ProcessBuilder(
                pythonExecutable,
                scriptPath
            );

            // working directory: project root directory (safepath-jdbc), script directory is placed in this directory
            File projectRoot = new File(System.getProperty("user.dir"));
            if (projectRoot.isDirectory()) {
                pb.directory(projectRoot);
            }

            pb.environment().put("PYTHONUNBUFFERED", "1");
            pb.redirectErrorStream(true);

            Process process = pb.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            int progress = 10;
            StringBuilder output = new StringBuilder();

            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
                if (progress < 90) {
                    progress += 5;
                    status.setProgress(progress);
                    status.setMessage("Processing: " + line);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode == 0) {
                status.setStatus(TaskStatusResponse.TaskStatus.COMPLETED);
                status.setMessage("Risk score update completed!");
                status.setProgress(100);
                status.setEndTime(LocalDateTime.now());
                lastSuccessfulUpdateTime = LocalDateTime.now();
            } else {
                status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
                status.setMessage("Script execution failed, exit code: " + exitCode);
                status.setErrorMessage(output.toString());
                status.setEndTime(LocalDateTime.now());
            }
        } catch (Exception e) {
            status.setStatus(TaskStatusResponse.TaskStatus.FAILED);
            status.setMessage("Execution error: " + e.getMessage());
            status.setErrorMessage(e.getClass().getName() + ": " + e.getMessage());
            status.setEndTime(LocalDateTime.now());
        }
    }

    private String resolveScriptPath() {
        // The script is now located in the data-process-insert/ directory under the project root
        File projectRoot = new File(System.getProperty("user.dir"));
        File script = new File(projectRoot, scriptRelativePath);
        return script.getAbsolutePath();
    }
}


