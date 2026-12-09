package com.blok.web;

import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import java.util.List;

public class Watchdog extends JobService {

    static void jadwal(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            ComponentName cn = new ComponentName(c, Watchdog.class);

            boolean ada = false;
            List<JobInfo> l = js.getAllPendingJobs();
            for (JobInfo j : l) {
                if (j.getId() == 1) ada = true;
            }
            if (!ada) {
                js.schedule(new JobInfo.Builder(1, cn)
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .build());
            }
            js.schedule(new JobInfo.Builder(2, cn)
                .setMinimumLatency(45 * 1000L)
                .setOverrideDeadline(120 * 1000L)
                .setPersisted(true)
                .build());
        } catch (Exception e) {
        }
    }

    static boolean aktif(Context c) {
        String s = Settings.Secure.getString(
            c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null
            && s.toLowerCase().contains(c.getPackageName().toLowerCase() + "/");
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        Notif.kanal(this);
        NotificationManager nm =
            (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (!aktif(this)) {
            nm.notify(2, Notif.buat(this,
                "Nonaktif. Ketuk untuk mengaktifkan di Aksesibilitas.", true, Notif.ALERT));
        } else if (!BlokService.hidup) {
            nm.notify(2, Notif.buat(this,
                "Belum berjalan. Matikan lalu nyalakan lagi di Aksesibilitas.", true, Notif.ALERT));
        } else {
            nm.cancel(2);
        }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return false;
    }
}
