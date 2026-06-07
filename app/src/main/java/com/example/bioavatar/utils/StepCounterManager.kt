package com.example.bioavatar.utils

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log

class StepCounterManager(private val context: Context) {

    private val sensorManager: SensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var stepSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var stepCount = 0
    private var isListening = false

    private val sensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            event?.let {
                stepCount = it.values[0].toInt()
                Log.d("StepCounter", "Шаги с датчика: $stepCount")
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            // Не используется
        }
    }

    /**
     * Проверяет, есть ли разрешение (на самом деле для шагомера не нужно специальное разрешение)
     */
    fun hasPermission(): Boolean {
        return hasStepSensor()
    }

    /**
     * Проверяет, есть ли на устройстве датчик шагомера
     */
    fun hasStepSensor(): Boolean {
        val hasSensor = stepSensor != null
        Log.d("StepCounter", "Датчик шагов: ${if (hasSensor) "есть" else "отсутствует"}")
        return hasSensor
    }

    /**
     * Получает количество шагов с момента последней перезагрузки устройства
     */
    fun getTodaySteps(): Int {
        return try {
            if (!hasStepSensor()) {
                Log.d("StepCounter", "Нет датчика шагов")
                return 0
            }

            // Регистрируем слушатель, чтобы получить значение
            sensorManager.registerListener(sensorEventListener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
            isListening = true

            // Даём время на получение данных
            Thread.sleep(100)

            // Отписываемся
            sensorManager.unregisterListener(sensorEventListener)
            isListening = false

            val result = stepCount
            Log.d("StepCounter", "Получено шагов: $result")
            result
        } catch (e: Exception) {
            Log.e("StepCounter", "Ошибка получения шагов: ${e.message}")
            0
        }
    }

    /**
     * Альтернативный метод с колбэком (асинхронный)
     */
    fun getTodayStepsAsync(callback: (Int) -> Unit) {
        if (!hasStepSensor()) {
            callback(0)
            return
        }

        sensorManager.registerListener(object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                event?.let {
                    val steps = it.values[0].toInt()
                    sensorManager.unregisterListener(this)
                    callback(steps)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
    }
}