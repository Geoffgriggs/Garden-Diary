package com.example.garden

import android.app.*
import android.content.Context
import android.content.Intent
import androidx.work.*
import java.util.concurrent.TimeUnit

class Reminders(c: Context, w: WorkerParameters) : Worker(c, w) {
    override fun doWork(): Result {
        val c = applicationContext
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("jobs", "Garden jobs", NotificationManager.IMPORTANCE_DEFAULT))
        if (!nm.areNotificationsEnabled()) return Result.success()
        val store = Store(c)
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        for (plant in store.plants()) for (j in due(plant)) {
            if (store.isDone(plant, j) || !store.shouldNotify(plant, j)) continue
            nm.notify((plant.id + j.title).hashCode(), Notification.Builder(c, "jobs")
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("${j.title}: ${plant.name}")
                .setContentText(j.advice)
                .setStyle(Notification.BigTextStyle().bigText(j.advice))
                .setContentIntent(open).setAutoCancel(true).build())
        }
        return Result.success()
    }
    companion object {
        fun schedule(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "daily", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Reminders>(1, TimeUnit.DAYS).build())
        fun now(c: Context) = WorkManager.getInstance(c).enqueue(OneTimeWorkRequestBuilder<Reminders>().build())
    }
}
