package com.example.garden

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.*
import java.time.temporal.TemporalAdjusters

class Reminders : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "weekly") notify(c, summary(load(c), LocalDate.now()))
        schedule(c)
    }
    companion object {
        fun schedule(c: Context) {
            var next = ZonedDateTime.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
                .with(LocalTime.NOON)
            if (!next.isAfter(ZonedDateTime.now())) next = next.plusWeeks(1)
            val alarm = c.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(c, 0, Intent(c, Reminders::class.java).setAction("weekly"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val time = next.toInstant().toEpochMilli()
            if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms())
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
        fun notify(c: Context, text: String) {
            if (text.isEmpty()) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("weekly", "Weekly garden jobs", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(1, Notification.Builder(c, "weekly").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Garden jobs this week").setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
