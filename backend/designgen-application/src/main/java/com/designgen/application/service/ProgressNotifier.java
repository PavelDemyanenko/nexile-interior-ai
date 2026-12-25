package com.designgen.application.service;

public interface ProgressNotifier {

    void notifyProgress(String taskId, String status, int progress, String message);

    void notifyCompletion(String taskId, String finalImagePath);

    void notifyFailure(String taskId, String error);
}
