// Sensor service: the temperatures `hwmon` knows about.

package dev.knshell.services

import dev.knshell.core.TemperatureListener
import dev.knshell.core.TemperatureReading
import dev.knshell.core.subscribeTemperatures

/**
 * Every temperature sensor of `hwmon`, ordered by id. Sensors of the proprietary NVIDIA driver are
 * not among them: the temperature of such a card is in [Services.gpu].
 */
class SensorsService : SampledService<List<TemperatureReading>>() {

    override fun subscribe(onSample: (List<TemperatureReading>) -> Unit): Any {
        val listener = object : TemperatureListener {
            override fun onTemperatures(readings: List<TemperatureReading>) = onSample(readings)
        }
        subscribeTemperatures(listener)
        return listener
    }
}
