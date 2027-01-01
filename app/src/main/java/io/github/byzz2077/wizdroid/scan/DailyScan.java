package io.github.byzz2077.wizdroid.scan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import io.github.byzz2077.wizdroid.R;
import io.github.byzz2077.wizdroid.core.FileQuery;
import io.github.byzz2077.wizdroid.core.Node;
import io.github.byzz2077.wizdroid.core.Sizes;
import io.github.byzz2077.wizdroid.core.Snapshot;
import io.github.byzz2077.wizdroid.core.StorageTree;
import io.github.byzz2077.wizdroid.ui.MainActivity;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Scans once a day while the phone is charging, so that there is always something to compare with. */
public final class DailyScan extends JobService {
    private static final int JOB = 1;
    private static final String CHANNEL = "watch";

    private Thread worker;

    /** Turns the daily scan on or off. Calling it again changes nothing. */
    public static void schedule(Context context, boolean on) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (!on) {
            scheduler.cancel(JOB);
        } else if (scheduler.getPendingJob(JOB) == null) {
            scheduler.schedule(new JobInfo.Builder(JOB, new ComponentName(context, DailyScan.class))
                    .setPeriodic(TimeUnit.DAYS.toMillis(1))
                    .setRequiresCharging(true)
                    .setPersisted(true)
                    .build());
        }
    }

    @Override
    public boolean onStartJob(JobParameters parameters) {
        if (!Platform.canReadFiles()) return false;
        worker = new Thread(() -> {
            try {
                StorageTree tree = new PhoneScanner(this).scan();
                long now = System.currentTimeMillis() / 1000;
                new History(this).add(Snapshot.of(tree, now));
                if (Watch.isOn(this)) check(Watch.load(this, now).run(tree.root));
            } catch (InterruptedException | RuntimeException e) {
                Log.w("WizDroid", "The daily scan did not finish", e);
            }
            jobFinished(parameters, false);
        }, "daily-scan");
        worker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters parameters) {
        worker.interrupt();
        return true;
    }

    private void check(List<Node> matches) {
        long size = FileQuery.totalSize(matches);
        if (size < Watch.LIMIT) return;
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, getString(R.string.watch_channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        notifications.notify(1, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_map)
                .setContentTitle(getString(R.string.watch_title, Sizes.format(size)))
                .setContentText(getResources().getQuantityString(
                        R.plurals.watch_text, matches.size(), matches.size()))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
