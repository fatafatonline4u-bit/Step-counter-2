package com.example.stepcounter

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvSteps: TextView
    private lateinit var tvDistance: TextView
    private lateinit var tvCalories: TextView
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnToggleService: Button
    private lateinit var btnReset: Button

    private var isTracking = false

    private val stepsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val steps = intent?.getIntExtra(StepCounterService.EXTRA_STEPS, 0) ?: 0
            updateUI(steps)
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val activityGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                permissions[Manifest.permission.ACTIVITY_RECOGNITION] == true
            } else {
                true
            }

            if (activityGranted) {
                startStepService()
            } else {
                Toast.makeText(
                    this,
                    "Activity Recognition permission is required to count steps.",
                    Toast.LENGTH_LONG
                ).show()
                tvStatus.text = "Status: Permission denied"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvSteps = findViewById(R.id.tvSteps)
        tvDistance = findViewById(R.id.tvDistance)
        tvCalories = findViewById(R.id.tvCalories)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)
        btnToggleService = findViewById(R.id.btnToggleService)
        btnReset = findViewById(R.id.btnReset)

        val sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val hasStepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
        if (!hasStepSensor) {
            tvStatus.text = "Status: No hardware step sensor detected"
        }

        val prefs = getSharedPreferences(StepCounterService.PREFS_NAME, Context.MODE_PRIVATE)
        updateUI(prefs.getInt(StepCounterService.KEY_TODAY_STEPS, 0))

        btnToggleService.setOnClickListener {
            if (!isTracking) {
                requestPermissionsAndStart()
            } else {
                stopStepService()
            }
        }

        btnReset.setOnClickListener {
            prefs.edit()
                .putInt(StepCounterService.KEY_BASELINE_STEPS, -1)
                .putInt(StepCounterService.KEY_TODAY_STEPS, 0)
                .apply()
            updateUI(0)
            Toast.makeText(this, "Today's step count reset", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(StepCounterService.ACTION_STEPS_UPDATED)
        ContextCompat.registerReceiver(
            this,
            stepsReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(stepsReceiver)
    }

    private fun requestPermissionsAndStart() {
        val neededPermissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (neededPermissions.isNotEmpty()) {
            permissionLauncher.launch(neededPermissions.toTypedArray())
        } else {
            startStepService()
        }
    }

    private fun startStepService() {
        val intent = Intent(this, StepCounterService::class.java)
        ContextCompat.startForegroundService(this, intent)
        isTracking = true
        btnToggleService.text = "Stop Tracking"
        tvStatus.text = "Status: Tracking active"
    }

    private fun stopStepService() {
        val intent = Intent(this, StepCounterService::class.java)
        stopService(intent)
        isTracking = false
        btnToggleService.text = "Start Tracking"
        tvStatus.text = "Status: Stopped"
    }

    private fun updateUI(steps: Int) {
        tvSteps.text = steps.toString()
        progressBar.progress = steps.coerceAtMost(progressBar.max)

        // Average stride ~0.78m per step, ~0.04 kcal per step
        val distanceKm = steps * 0.00078
        val calories = (steps * 0.04).toInt()

        tvDistance.text = String.format(Locale.getDefault(), "%.2f km", distanceKm)
        tvCalories.text = "$calories kcal"
    }
}
