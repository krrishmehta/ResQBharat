package com.krinsa.resqbharat.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class FileDownloadService extends Service {
    public static final String ACTION_START = "ACTION_START_DOWNLOAD";
    public static final String ACTION_CANCEL = "ACTION_CANCEL_DOWNLOAD";
    public static final String EXTRA_URL = "extra_url";
    public static final String EXTRA_FILE_NAME = "extra_file_name";

    private static final String CHANNEL_ID = "secure_download_channel";
    private static final int NOTIFICATION_ID = 1001;

    private ExecutorService executorService;
    private NotificationManager notificationManager;
    private Call currentCall;
    private volatile boolean isCancelled = false;

    @Override
    public void onCreate() {
        super.onCreate();
        executorService = Executors.newSingleThreadExecutor();
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        String action = intent.getAction();
        if (ACTION_CANCEL.equals(action)) {
            cancelDownload();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)) {
            String fileUrl = intent.getStringExtra(EXTRA_URL);
            String fileName = intent.getStringExtra(EXTRA_FILE_NAME);

            if (fileUrl == null || fileName == null) {
                stopSelf();
                return START_NOT_STICKY;
            }

            isCancelled = false;
            Notification initialNotification = buildNotification(fileName, 0, true);

            // Promote to Foreground Service (handles Android 14+ service type)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFICATION_ID, initialNotification);
            }

            executorService.execute(() -> downloadFile(fileUrl, fileName));
        }

        return START_NOT_STICKY;
    }

    private void downloadFile(String fileUrl, String fileName) {
        File privateDir = new File(getFilesDir(), "offline_maps/");
        if (!privateDir.exists()) privateDir.mkdirs();

        File tempFile = new File(privateDir, fileName + ".tmp");
        File finalFile = new File(privateDir, fileName);

        OkHttpClient client = new OkHttpClient();
        Request request = new Request.Builder().url(fileUrl).build();
        currentCall = client.newCall(request);

        try (Response response = currentCall.execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                finishWithStatus("Download failed", true);
                return;
            }

            long totalBytes = response.body().contentLength(); // -1 if server doesn't send Content-Length
            long downloadedBytes = 0;
            long lastUpdateTime = 0;

            try (InputStream input = response.body().byteStream();
                 FileOutputStream output = new FileOutputStream(tempFile)) {

                byte[] buffer = new byte[8192];
                int bytesRead;

                while ((bytesRead = input.read(buffer)) != -1) {
                    if (isCancelled) {
                        tempFile.delete();
                        stopServiceCleanly();
                        return;
                    }

                    output.write(buffer, 0, bytesRead);
                    downloadedBytes += bytesRead;

                    // Throttle UI updates to every 500ms so SystemUI doesn't lag or drop notifications
                    long now = System.currentTimeMillis();
                    if (now - lastUpdateTime >= 500) {
                        lastUpdateTime = now;
                        if (totalBytes > 0) {
                            int progress = (int) ((downloadedBytes * 100) / totalBytes);
                            updateProgressNotification(fileName, progress, false);
                        } else {
                            // Indeterminate progress if total file size is unknown
                            updateProgressNotification(fileName, 0, true);
                        }
                    }
                }
                output.flush();
            }

            if (finalFile.exists()) finalFile.delete();
            if (tempFile.renameTo(finalFile)) {
                finishWithStatus("Download complete: " + fileName, false);
            } else {
                finishWithStatus("Failed to save file", true);
            }

        } catch (Exception e) {
            if (tempFile.exists()) tempFile.delete();
            if (!isCancelled) {
                finishWithStatus("Download error", true);
            } else {
                stopServiceCleanly();
            }
        }
    }

    private void cancelDownload() {
        isCancelled = true;
        if (currentCall != null) {
            currentCall.cancel(); // Immediately aborts the network stream
        }
        stopServiceCleanly();
    }

    private void updateProgressNotification(String fileName, int progress, boolean indeterminate) {
        Notification notification = buildNotification(fileName, progress, indeterminate);
        notificationManager.notify(NOTIFICATION_ID, notification);
    }

    private Notification buildNotification(String fileName, int progress, boolean indeterminate) {
        // Cancel button intent inside the notification
        Intent cancelIntent = new Intent(this, FileDownloadService.class);
        cancelIntent.setAction(ACTION_CANCEL);
        PendingIntent cancelPendingIntent = PendingIntent.getService(
                this, 0, cancelIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String contentText = indeterminate ? "Downloading..." : progress + "%";

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Downloading " + fileName)
                .setContentText(contentText)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOnlyAlertOnce(true) // Prevents sound/vibration on every progress tick
                .setOngoing(true)
                .setProgress(100, progress, indeterminate)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
                .build();
    }

    private void finishWithStatus(String message, boolean isError) {
        // Detach notification from foreground service so it stays visible after service stops
        stopForeground(STOP_FOREGROUND_DETACH);

        Notification doneNotification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(isError ? "Download Failed" : "Download Complete")
                .setContentText(message)
                .setSmallIcon(isError ? android.R.drawable.stat_notify_error : android.R.drawable.stat_sys_download_done)
                .setAutoCancel(true)
                .build();

        notificationManager.notify(NOTIFICATION_ID, doneNotification);
        stopSelf();
    }

    private void stopServiceCleanly() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "File Downloads",
                    NotificationManager.IMPORTANCE_LOW // Low importance avoids noisy alerts while updating
            );
            notificationManager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (executorService != null) {
            executorService.shutdownNow();
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
