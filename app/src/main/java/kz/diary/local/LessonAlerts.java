package kz.diary.local;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Local best-effort alarm chain. No network, exact-alarm permission or foreground service. */
public final class LessonAlerts {
    private static final String PREF = "lesson_alerts_v1", KEY_QUEUE = "queue",
        ACTION = "kz.diary.local.action.LESSON_REMINDER", CHANNEL = "lesson_reminders_v1";
    private static final int ALARM_REQUEST = 727, OPEN_REQUEST = 728, MAX_ALERTS = 256;
    static final int DEFAULT_LEAD = 15;

    public static final class Occurrence {
        final String id, subject, room;
        final long startMillis;
        public Occurrence(String stableOccurrenceId, long startEpochMillis, String subject, String room) {
            if (stableOccurrenceId == null || stableOccurrenceId.isEmpty() || stableOccurrenceId.length() > 120
                || subject == null || subject.trim().isEmpty() || startEpochMillis <= 0)
                throw new IllegalArgumentException("Некорректная пара для напоминания");
            this.id = stableOccurrenceId;
            this.startMillis = startEpochMillis;
            this.subject = bounded(subject, 160);
            this.room = room == null ? "" : bounded(room, 80);
        }
    }
    static final class Alarm {
        final Occurrence event;
        final long triggerMillis;
        Alarm(Occurrence event, long triggerMillis) {
            this.event = event;
            this.triggerMillis = triggerMillis;
        }
    }

    private static String bounded(String value, int max) {
        return value.trim().substring(0, Math.min(value.trim().length(), max));
    }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
    public static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", false); }
    public static int leadMinutes(Context c) { return boundedLead(prefs(c).getInt("lead", DEFAULT_LEAD)); }
    static int boundedLead(int value) { return Math.max(1, Math.min(180, value)); }

    public static boolean canNotify(Context c) {
        if (Build.VERSION.SDK_INT >= 33
            && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return false;
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    /** Permission is requested by the caller only when the user explicitly enables reminders. */
    public static synchronized void configure(Context c, boolean on, int lead) {
        lead = boundedLead(lead);
        if (enabled(c) == on && leadMinutes(c) == lead) return;
        prefs(c).edit().putBoolean("enabled", on).putInt("lead", lead).remove(KEY_QUEUE).apply();
        cancel(c);
    }

    /** Pass visible/effective occurrences, excluding cancelled entries, from several coming weeks. */
    public static synchronized void refresh(Context c, List<Occurrence> occurrences) {
        if (!enabled(c) || !canNotify(c)) {
            if (prefs(c).contains(KEY_QUEUE)) prefs(c).edit().remove(KEY_QUEUE).apply();
            cancel(c);
            return;
        }
        List<Alarm> next = buildQueue(System.currentTimeMillis(), leadMinutes(c), occurrences, read(c));
        String json = serialize(next);
        if (json.equals(prefs(c).getString(KEY_QUEUE, ""))) {
            if (!next.isEmpty() && alarmIntent(c, PendingIntent.FLAG_NO_CREATE) == null) arm(c, next);
            return;
        }
        prefs(c).edit().putString(KEY_QUEUE, json).apply();
        arm(c, next);
    }

    /** Re-arm once on app start if Android previously stopped the pending alarm. */
    public static synchronized void rearm(Context c) {
        if (enabled(c) && canNotify(c)) arm(c, read(c));
    }

    static List<Alarm> buildQueue(long now, int lead, List<Occurrence> candidates, List<Alarm> previous) {
        List<Alarm> next = new ArrayList<>();
        Map<String, Long> pendingAt = new HashMap<>();
        for (Alarm old : previous) pendingAt.put(key(old.event), old.triggerMillis);
        for (Occurrence e : candidates) {
            if (e.startMillis <= now) continue;
            long trigger = e.startMillis - boundedLead(lead) * 60_000L;
            // Keep already-queued alarms that Android delayed, but never recreate a fired one.
            Long pending = pendingAt.get(key(e));
            if (trigger > now || (pending != null && pending == trigger)) next.add(new Alarm(e, trigger));
        }
        next.sort(Comparator.comparingLong((Alarm a) -> a.triggerMillis).thenComparing(a -> a.event.id));
        Set<String> seen = new HashSet<>();
        List<Alarm> bounded = new ArrayList<>(Math.min(next.size(), MAX_ALERTS));
        for (Alarm alarm : next) {
            if (seen.add(key(alarm.event))) bounded.add(alarm);
            if (bounded.size() >= MAX_ALERTS) break;
        }
        return bounded;
    }

    private static String key(Occurrence e) { return e.id + ":" + e.startMillis; }
    private static String serialize(List<Alarm> queue) {
        JSONArray rows = new JSONArray();
        for (Alarm a : queue) try {
            Occurrence e = a.event;
            rows.put(new JSONObject().put("id", e.id).put("subject", e.subject).put("room", e.room)
                .put("start", e.startMillis).put("at", a.triggerMillis));
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        return rows.toString();
    }

    private static List<Alarm> read(Context c) {
        List<Alarm> queue = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(prefs(c).getString(KEY_QUEUE, "[]"));
            for (int i = 0; i < Math.min(rows.length(), MAX_ALERTS); i++) {
                JSONObject row = rows.getJSONObject(i);
                queue.add(new Alarm(new Occurrence(row.getString("id"), row.getLong("start"),
                    row.getString("subject"), row.getString("room")), row.getLong("at")));
            }
        } catch (JSONException | IllegalArgumentException badData) { queue.clear(); }
        return queue;
    }

    private static PendingIntent alarmIntent(Context c, int flags) {
        return PendingIntent.getBroadcast(c, ALARM_REQUEST,
            new Intent(c, Receiver.class).setAction(ACTION), flags | PendingIntent.FLAG_IMMUTABLE);
    }
    private static void cancel(Context c) {
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        PendingIntent pending = alarmIntent(c, PendingIntent.FLAG_NO_CREATE);
        if (pending != null) {
            if (alarms != null) alarms.cancel(pending);
            pending.cancel();
        }
    }
    private static void arm(Context c, List<Alarm> queue) {
        if (queue.isEmpty()) { cancel(c); return; }
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        if (alarms != null) {
            long at = Math.max(queue.get(0).triggerMillis, System.currentTimeMillis() + 100L);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(c, PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }

    private static synchronized void fire(Context c) {
        if (!enabled(c) || !canNotify(c)) { cancel(c); return; }
        long now = System.currentTimeMillis();
        List<Alarm> due = new ArrayList<>(), next = new ArrayList<>();
        for (Alarm a : read(c)) {
            if (a.event.startMillis <= now) continue; // Never alert once a class has begun.
            if (a.triggerMillis <= now) due.add(a);
            else next.add(a);
        }
        prefs(c).edit().putString(KEY_QUEUE, serialize(next)).apply();
        arm(c, next);
        for (Alarm alarm : due) post(c, alarm.event);
    }

    private static void post(Context c, Occurrence e) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        if (manager == null || !canNotify(c)) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
            "Напоминания о парах", NotificationManager.IMPORTANCE_DEFAULT));
        String start = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(e.startMillis));
        String detail = "Начало в " + start + (e.room.isEmpty() ? "" : " · " + e.room);
        Notification.Builder builder = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(e.subject)
            .setContentText(detail).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        Intent launch = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (launch != null)
            builder.setContentIntent(PendingIntent.getActivity(c, OPEN_REQUEST, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        try { manager.notify(key(e), 1, builder.build()); }
        catch (SecurityException ignored) { /* Notification permission changed since the preceding check. */ }
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent intent) {
            String action = intent.getAction();
            if (ACTION.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) fire(c);
        }
    }
    private LessonAlerts() {}
}
