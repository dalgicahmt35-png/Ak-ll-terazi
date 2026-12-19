package com.ahmet.akilliterazi

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var status: TextView
    private lateinit var angleText: TextView
    private lateinit var resultText: TextView
    private lateinit var widthInput: EditText
    private lateinit var depthInput: EditText
    private var angleAcross = 0.0
    private var angleFrontBack = 0.0
    private var calibratedX = 0.0
    private var calibratedY = 0.0
    private var calibrated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        buildScreen()
        status.text = if (accelerometer == null) {
            "Bu telefonda ivmeölçer bulunamadı."
        } else {
            "Telefonu ölçülecek yüzeye, ekran yukarı bakacak şekilde yerleştirin."
        }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFFF4F6F8.toInt())
        }
        fun heading(text: String, size: Float = 20f) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(0xFF17212B.toInt())
            setPadding(0, 8, 0, 8)
        }
        root.addView(heading("AKILLI TERAZİ 4N", 25f))
        root.addView(heading("Dört ayak için teorik takoz hesabı", 16f))
        status = heading("Sensör bekleniyor…", 14f)
        root.addView(status)

        val dimensions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        widthInput = EditText(this).apply {
            hint = "Genişlik cm"
            setText("100")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        depthInput = EditText(this).apply {
            hint = "Derinlik cm"
            setText("40")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        dimensions.addView(widthInput, LinearLayout.LayoutParams(0, -2, 1f))
        dimensions.addView(depthInput, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(dimensions)

        angleText = heading("Eğim: --", 16f)
        root.addView(angleText)

        val calibrateButton = Button(this).apply {
            text = "SIFIRLA / KALİBRE ET"
            setOnClickListener {
                calibratedX = angleAcross
                calibratedY = angleFrontBack
                calibrated = true
                status.text = "Kalibrasyon alındı. Bu konum referans kabul edildi."
                calculate()
            }
        }
        root.addView(calibrateButton)

        val calculateButton = Button(this).apply {
            text = "TAKOZ HESAPLA"
            setOnClickListener { calculate() }
        }
        root.addView(calculateButton)

        resultText = heading("Ölçüm sonucu burada görünecek.", 17f)
        root.addView(resultText)

        root.addView(heading("Kullanım", 18f))
        root.addView(heading(
            "1. Telefonu yüzeye ekran yukarı bakacak şekilde koyun.\n" +
            "2. Telefonun üst kenarını nesnenin arka yönüne hizalayın.\n" +
            "3. Sıfırla/Kalibre Et düğmesine basın.\n" +
            "4. Takoz Hesapla ile dört köşe farkını görün.\n\n" +
            "Not: Sonuçlar düzlemsel yüzey varsayımıyla teorik hesaplamadır. " +
            "Zemin, ayak teması, yüzey eğriliği ve burulma ayrıca kontrol edilmelidir.",
            13f
        ))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        super.onPause()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0].toDouble()
        val y = event.values[1].toDouble()
        val z = event.values[2].toDouble()
        if (sqrt(x*x + y*y + z*z) < 0.1) return

        // Device is expected to lie screen-up. Angles are relative to gravity.
        angleAcross = Math.toDegrees(atan2(x, sqrt(y*y + z*z)))
        angleFrontBack = Math.toDegrees(atan2(y, sqrt(x*x + z*z)))
        val dx = angleAcross - if (calibrated) calibratedX else 0.0
        val dy = angleFrontBack - if (calibrated) calibratedY else 0.0
        angleText.text = String.format(
            Locale("tr", "TR"),
            "Anlık eğim — en: %.2f° | boy: %.2f°",
            dx, dy
        )
    }

    private fun readCm(edit: EditText, fallback: Double): Double =
        edit.text.toString().trim().replace(',', '.').toDoubleOrNull()
            ?.takeIf { it > 0.0 } ?: fallback

    private fun calculate() {
        val widthM = readCm(widthInput, 100.0) / 100.0
        val depthM = readCm(depthInput, 40.0) / 100.0
        val dx = angleAcross - if (calibrated) calibratedX else 0.0
        val dy = angleFrontBack - if (calibrated) calibratedY else 0.0
        val slopeX = tan(Math.toRadians(dx))
        val slopeY = tan(Math.toRadians(dy))

        // Estimated surface height at each corner, in millimetres.
        val corners = listOf(
            "Sol arka" to (slopeX * -widthM / 2.0 + slopeY * depthM / 2.0),
            "Sağ arka" to (slopeX * widthM / 2.0 + slopeY * depthM / 2.0),
            "Sol ön" to (slopeX * -widthM / 2.0 - slopeY * depthM / 2.0),
            "Sağ ön" to (slopeX * widthM / 2.0 - slopeY * depthM / 2.0)
        ).map { it.first to it.second * 1000.0 }

        val highest = corners.maxOf { it.second }
        val output = corners.joinToString("\n") { (name, height) ->
            String.format(Locale("tr", "TR"), "%s: %.1f mm takoz", name, max(0.0, highest - height))
        }
        resultText.text = "ÖNERİLEN TEORİK TAKOZLAR\n$output\n\n" +
            "En yüksek köşeye göre hesaplanmıştır. İşaret yönünü ve telefon hizasını " +
            "kontrollü bir referans ölçümüyle doğrulayın."
    }
}
