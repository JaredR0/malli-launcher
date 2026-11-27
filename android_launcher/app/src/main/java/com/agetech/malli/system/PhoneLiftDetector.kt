package com.agetech.malli.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Detector físico de levantamiento del teléfono (acelerómetro, 0 permisos extra).
 * Cuando suena una medicina, alarma, temporizador o recordatorio:
 * 1. Espera ~400 ms para medir la posición inicial de reposo (sobre mesa/buró).
 * 2. Al detectar que el adulto mayor levanta el teléfono (inclinación > ~26° o impulso claro),
 *    dispara onPhoneLifted() una sola vez para apagar el tono y que MALLI hable lo que toca.
 */
class PhoneLiftDetector(
    context: Context,
    private val onPhoneLifted: () -> Unit
) : SensorEventListener {

    companion object {
        private const val SETTLE_MS = 450L
        private const val GRAVITY_NOMINAL = 9.81f
        private const val LINEAR_ACCEL_THRESHOLD = 1.9f
        private const val COS_TILT_THRESHOLD = 0.895f // ~26.5 grados de cambio respecto al reposo

        /** Función pura verificable en pruebas JVM sin hardware físico. */
        fun isLiftMotion(
            baseX: Float,
            baseY: Float,
            baseZ: Float,
            curX: Float,
            curY: Float,
            curZ: Float
        ): Boolean {
            val baseMag = sqrt((baseX * baseX + baseY * baseY + baseZ * baseZ).toDouble()).toFloat()
            val curMag = sqrt((curX * curX + curY * curY + curZ * curZ).toDouble()).toFloat()
            if (baseMag < 1f || curMag < 1f) return false

            // 1. Impulso claro al levantar el dispositivo
            val accelDelta = abs(curMag - GRAVITY_NOMINAL)
            if (accelDelta >= LINEAR_ACCEL_THRESHOLD) return true

            // 2. Cambio claro de orientación/inclinación al tomar el teléfono de la mesa
            val dot = (baseX * curX + baseY * curY + baseZ * curZ) / (baseMag * curMag)
            return dot <= COS_TILT_THRESHOLD
        }
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var active = false
    private var triggered = false
    private var startTimeMs = 0L
    private var hasBaseline = false
    private var baseX = 0f
    private var baseY = 0f
    private var baseZ = 0f
    private var consecutiveHits = 0

    fun start() {
        if (active || accelerometer == null) return
        active = true
        triggered = false
        hasBaseline = false
        consecutiveHits = 0
        startTimeMs = System.currentTimeMillis()
        try {
            sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        } catch (_: Exception) {
            active = false
        }
    }

    fun stop() {
        if (!active) return
        active = false
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!active || triggered || event == null || event.values.size < 3) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val elapsed = System.currentTimeMillis() - startTimeMs

        if (elapsed < SETTLE_MS) {
            if (!hasBaseline) {
                baseX = x; baseY = y; baseZ = z
                hasBaseline = true
            } else {
                // Suavizado exponencial de la postura inicial en reposo
                baseX = baseX * 0.7f + x * 0.3f
                baseY = baseY * 0.7f + y * 0.3f
                baseZ = baseZ * 0.7f + z * 0.3f
            }
            return
        }

        if (!hasBaseline) {
            baseX = x; baseY = y; baseZ = z
            hasBaseline = true
            return
        }

        if (isLiftMotion(baseX, baseY, baseZ, x, y, z)) {
            consecutiveHits++
            if (consecutiveHits >= 2) {
                triggered = true
                stop()
                onPhoneLifted()
            }
        } else {
            consecutiveHits = 0
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No requerido
    }
}
