package com.example.stepcounter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StepCounterService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var stepCounterSensor: Sensor? = null

    companion object {
        const val CHANNEL_ID = "step_counter_channel"
        const val NOTIFICATION_ID = 1001
        const val PREFS_NAME = "step_counter_prefs"
        const val KEY_BASELINE_STEPS = "baseline_steps"
        const val KEY_TODAY_STEPS = "today_steps"
        const val KEY_LAST_DATE = "last_date"
        const val ACTION_STEPS_UPDATED = "com.example.stepcounter.STEPS_UPDATED"
        const val EXTRA_STEPS = "extra_steps"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val currentSteps = getSavedTodaySteps()
        startForeground(NOTIFICATION_ID, buildNotification(currentSteps))

        stepCounterSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }

        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_STEP_COUNTER) {
            val totalSinceBoot = event.values[0].toInt()
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val todayDate = getTodayDateString()
            val savedDate = prefs.getString(KEY_LAST_DATE, todayDate)

            var baseline = prefs.getInt(KEY_BASELINE_STEPS, -1)

            // Reset baseline on a new day or first run
            if (baseline == -1 || savedDate != todayDate || totalSinceBoot < baseline) {
                baseline = totalSinceBoot
                prefs.edit()
                    .putInt(KEY_BASELINE_STEPS, baseline)
                    .putString(KEY_LAST_DATE, todayDate)
                    .apply()
            }

            val todaySteps = (totalSinceBoot - baseline).coerceAtLeast(0)
            prefs.edit().putInt(KEY_TODAY_STEPS, todaySteps).apply()

            updateNotification(todaySteps)

            val updateIntent = Intent(ACTION_STEPS_UPDATED).apply {
                setPackage(packageName)
                putExtra(EXTRA_STEPS, todaySteps)
            }
            sendBroadcast(updateIntent)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not needed for step counter
    }

    override fun onDestroy() {
        super.onDestroy()
        sensorManager.unregisterListener(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun getSavedTodaySteps(): Int {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_TODAY_STEPS, 0)
    }

    private fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Step Counter Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows your current daily step count"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(steps: Int): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Step Counter Active")
            .setContentText("$steps steps taken today")
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(steps: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(steps))
    }
}
