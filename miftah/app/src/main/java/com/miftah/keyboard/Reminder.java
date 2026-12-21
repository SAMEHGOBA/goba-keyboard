package com.miftah.keyboard;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Calendar;

/**
 * v2.27: once a month, from the day he first opened the full-backup screen, remind him to take one.
 * No network, no server: the alarm is local and the notification is built here.
 */
public class Reminder {
    private static final String CH = "backup_reminder";
    private static final int NOTIF_ID = 2101;

    public static long startedAt(Context c) {
        return Prefs.sp(c).getLong("backup_reminder_start", 0L);
    }

    public static long nextAt(Context c) {
        return Prefs.sp(c).getLong("backup_reminder_next", 0L);
    }

    /** Called the first time he opens the full-backup screen: the monthly clock starts here. */
    public static void startClock(Context c) {
        if (startedAt(c) == 0L) {
            long now = System.currentTimeMillis();
            Prefs.sp(c).edit()
                    .putLong("backup_reminder_start", now)
                    .putLong("backup_reminder_next", plusOneMonth(now))
                    .apply();
        }
        arm(c);
    }

    /** Re-arms the alarm whenever the app is alive, so a reboot only delays it until next use. */
    public static void arm(Context c) {
        long next = nextAt(c);
        if (next == 0L) return;
        long now = System.currentTimeMillis();
        if (next < now) next = plusOneMonth(now);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(c, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        } catch (Throwable ignored) { }
    }

    private static PendingIntent pending(Context c, int flags) {
        Intent i = new Intent(c, ReminderReceiver.class);
        int f = flags;
        if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, 1, i, f);
    }

    private static long plusOneMonth(long from) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(from);
        cal.add(Calendar.MONTH, 1);
        return cal.getTimeInMillis();
    }

    public static boolean canPost(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    /** The alarm fired: show the reminder, then set the next one a month out. */
    public static void fire(Context c) {
        long now = System.currentTimeMillis();
        Prefs.sp(c).edit().putLong("backup_reminder_next", plusOneMonth(now)).apply();
        show(c);
        arm(c);
    }

    public static void show(Context c) {
        if (!canPost(c)) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "تذكير النسخة الاحتياطية", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("تذكير شهري بعمل نسخة كاملة من الكيبورد");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, SettingsActivity.class);
        open.putExtra("open_snapshot", true);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(c, 2, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CH)
                : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("نسخة احتياطية شهرية • Monthly backup")
                .setContentText("بقالك شهر ما عملتش نسخة كاملة من الكيبورد. دوس هنا تعمل ملف فيه التطبيق وإعداداتك وكلماتك.")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "بقالك شهر ما عملتش نسخة كاملة من الكيبورد. دوس هنا تعمل ملف ZIP فيه التطبيق نفسه وإعداداتك والكلمات اللي الكيبورد اتعلمها وكل اللي نسخته، وتحفظه في المكان اللي يعجبك.\n\n"
                                + "A month has passed since your last full backup. Tap to save one file holding the app, your settings and your words."))
                .setContentIntent(pi)
                .setAutoCancel(true);
        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (Throwable ignored) { }
    }
}
