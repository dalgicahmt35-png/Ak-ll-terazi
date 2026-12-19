package com.ahmet.akilliterazi

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

class MainActivity : Activity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var statusText: TextView
    private lateinit var angleText: TextView
    private lateinit var resultViews: List<TextView>
    private lateinit var widthInput: EditText
    private lateinit var depthInput: EditText
    private lateinit var diagram: PlanView
    private var angleAcross = 0.0
    private var angleFrontBack = 0.0
    private var filteredX = 0.0
    private var filteredY = 0.0
    private var hasSensorSample = false
    private val sensorWindow = ArrayDeque<FloatArray>()
    private val windowSize = 40
    private var measuredAcross = 0.0
    private var measuredFrontBack = 0.0
    private var cornerValues = listOf(0.0, 0.0, 0.0, 0.0)

    private val navy = Color.rgb(5, 17, 38)
    private val panel = Color.rgb(10, 39, 75)
    private val blue = Color.rgb(30, 150, 255)
    private val green = Color.rgb(22, 220, 112)
    private val white = Color.WHITE
    private val muted = Color.rgb(170, 197, 225)

    private fun thirty() = 39
    private fun sixty() = 75

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        buildScreen()
        statusText.text = if (accelerometer == null) "İvmeölçer bulunamadı" else "● CİHAZ HAZIR  •  Telefonu arka kenarın ortasına yerleştirin"
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun background(color: Int, stroke: Int = 0, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun text(value: String, size: Float, color: Int = white, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = this@MainActivity.background(Color.rgb(9, 29, 57), blue, 18)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(18))
            setBackgroundColor(navy)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(navy) }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(16))
        }
        header.addView(text("⚖  AKILLI TERAZİ 4N", 27f, white, true))
        header.addView(text("Ölçüm ve dört köşe takoz analizi", 15f, muted))
        content.addView(header)

        val dimensions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        widthInput = numberField("Genişlik cm", "100")
        depthInput = numberField("Derinlik cm", "40")
        dimensions.addView(widthInput, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginEnd = dp(6) })
        dimensions.addView(depthInput, LinearLayout.LayoutParams(0, dp(58), 1f).apply { marginStart = dp(6) })
        content.addView(dimensions)

        val start = Button(this).apply {
            text = "▶   ÖLÇÜMÜ HESAPLA"
            textSize = 16f
            setTextColor(white)
            background = this@MainActivity.background(Color.rgb(0, 105, 220), blue, 16)
            setOnClickListener { calculate() }
        }
        content.addView(start, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) })

        val statusCard = card().apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(4, 65, 48))
            addView(text("✓  CİHAZ HAZIR", 16f, green, true))
            angleText = text("Ölçüm bekleniyor", 15f, white, true)
            addView(angleText)
            statusText = text("Otomatik yerçekimi referansı aktif. Telefonu arka kenarın ortasına yerleştirin.", 12f, muted)
            addView(statusText)
        }
        content.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        content.addView(sectionTitle("ÜSTTEN GÖRÜNÜŞ"))
        diagram = PlanView()
        content.addView(diagram, LinearLayout.LayoutParams(-1, dp(270)))

        content.addView(sectionTitle("DÖRT KÖŞE TAKOZ DEĞERLERİ"))
        val names = listOf("SOL ARKA", "SAĞ ARKA", "SOL ÖN", "SAĞ ÖN")
        val colors = listOf(green, Color.rgb(255, 190, 25), blue, Color.rgb(190, 90, 255))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val firstRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val secondRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        resultViews = names.indices.map { i ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = this@MainActivity.background(Color.rgb(11, 27, 50), colors[i], 14)
                addView(text(names[i], 12f, muted, true).apply { gravity = Gravity.CENTER })
            }
            val value = text("0,0 mm", 22f, colors[i], true).apply { gravity = Gravity.CENTER }
            tile.addView(value)
            val row = if (i < 2) firstRow else secondRow
            row.addView(tile, LinearLayout.LayoutParams(0, dp(82), 1f).apply {
                if (i % 2 == 0) marginEnd = dp(5) else marginStart = dp(5)
                bottomMargin = dp(8)
            })
            value
        }
        grid.addView(firstRow)
        grid.addView(secondRow)
        content.addView(grid)

        val reset = Button(this).apply {
            text = "SIFIRLA"
            setOnClickListener { resetResults() }
        }
        content.addView(reset, LinearLayout.LayoutParams(-1, dp(52)))
        content.addView(text("HASSAS ÖLÇÜM  •  AKILLI ÇÖZÜM", 12f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(6))
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
        calculate()
    }

    private fun numberField(label: String, value: String): EditText =
        EditText(this).apply {
            hint = label
            setText(value)
            textSize = 18f
            setTextColor(white)
            setHintTextColor(muted)
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            background = this@MainActivity.background(Color.rgb(8, 25, 48), blue, 14)
            setPadding(dp(8), 0, dp(8), 0)
        }

    private fun sectionTitle(value: String): TextView = text(value, 17f, white, true).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(18), 0, dp(10))
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        super.onPause()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != accelerometer?.type) return
        val sample = event ?: return
        val x = sample.values[0]; val y = sample.values[1]; val z = sample.values[2]
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return
        if (sqrt((x*x + y*y + z*z).toDouble()) < 1.0) return
        sensorWindow.addLast(floatArrayOf(x, y, z))
        while (sensorWindow.size > windowSize) sensorWindow.removeFirst()
        hasSensorSample = sensorWindow.size >= windowSize
        statusText.text = if (hasSensorSample)
            "40 sensör örneği hazır • Telefonu sabit tutup hesaplayın."
        else "Ölçüm hazırlanıyor: ${sensorWindow.size}/$windowSize örnek"
    }

    private fun calculate() {
        if (!::widthInput.isInitialized || sensorWindow.size < windowSize) {
            if (::statusText.isInitialized) statusText.text = "Sensör verisi hazırlanıyor. Telefonu sabit tutun."
            return
        }
        val samples = sensorWindow.toList()
        val mx = samples.map { it[0].toDouble() }.average()
        val my = samples.map { it[1].toDouble() }.average()
        val mz = samples.map { it[2].toDouble() }.average()
        fun deviation(axis: Int, mean: Double): Double =
            sqrt(samples.map { (it[axis].toDouble() - mean) * (it[axis].toDouble() - mean) }.average())
        val noise = max(deviation(0, mx), max(deviation(1, my), deviation(2, mz)))
        if (noise > 0.18) {
            statusText.text = String.format(Locale("tr", "TR"),
                "Telefon sabit değil (%.2f). Sabitleyip tekrar deneyin.", noise)
            return
        }
        measuredAcross = Math.toDegrees(atan2(mx, sqrt(my*my + mz*mz)))
        measuredFrontBack = Math.toDegrees(atan2(my, sqrt(mx*mx + mz*mz)))
        angleAcross = measuredAcross
        angleFrontBack = measuredFrontBack
        updateResults()
        angleText.text = String.format(Locale("tr", "TR"),
            "Eğim: %.2f°  •  En: %.2f°  •  Boy: %.2f°",
            sqrt(measuredAcross*measuredAcross + measuredFrontBack*measuredFrontBack),
            measuredAcross, measuredFrontBack)
        statusText.text = String.format(Locale("tr", "TR"),
            "Ölçüm tamamlandı • 40 örnek ortalaması • Gürültü %.2f", noise)
    }

    private fun resetResults() {
        measuredAcross = 0.0
        measuredFrontBack = 0.0
        cornerValues = listOf(0.0, 0.0, 0.0, 0.0)
        if (::resultViews.isInitialized) resultViews.forEach { it.text = "0,0 mm" }
        if (::angleText.isInitialized) angleText.text = "Eğim: 0,00°"
        if (::statusText.isInitialized) statusText.text = "Sonuçlar sıfırlandı. Yeni ölçüm için telefonu sabit tutup hesapla'ya basın."
        if (::diagram.isInitialized) diagram.invalidate()
    }

    private fun updateResults() {
        val widthM = readCm(widthInput, 100.0) / 100.0
        val depthM = readCm(depthInput, 40.0) / 100.0
        val sx = tan(Math.toRadians(measuredAcross))
        val sy = tan(Math.toRadians(measuredFrontBack))
        val corners = listOf(
            sx * -widthM / 2.0 + sy * depthM / 2.0,
            sx * widthM / 2.0 + sy * depthM / 2.0,
            sx * -widthM / 2.0 - sy * depthM / 2.0,
            sx * widthM / 2.0 - sy * depthM / 2.0
        ).map { it * 1000.0 }
        val highest = corners.maxOrNull() ?: 0.0
        cornerValues = corners.map { max(0.0, highest - it) }
        if (::resultViews.isInitialized) resultViews.forEachIndexed { index, view ->
            view.text = String.format(Locale("tr", "TR"), "%.1f mm", cornerValues[index])
        }
        if (::diagram.isInitialized) diagram.invalidate()
    }

    private fun readCm(edit: EditText, fallback: Double): Double =
        edit.text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: fallback

    private inner class PlanView : View(this@MainActivity) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            p.color = Color.rgb(7, 27, 54)
            canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(16).toFloat(), dp(16).toFloat(), p)
            p.color = blue
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp(1).toFloat()
            val left = w * .13f
            val right = w * .87f
            val top = h * .20f
            val bottom = h * .79f
            canvas.drawRoundRect(RectF(left, top, right, bottom), dp(12).toFloat(), dp(12).toFloat(), p)
            p.style = Paint.Style.FILL
            p.color = Color.rgb(36, 67, 102)
            canvas.drawRoundRect(RectF(left + dp(5), top + dp(5), right - dp(5), bottom - dp(5)), dp(10).toFloat(), dp(10).toFloat(), p)

            val labels = listOf("Sol Arka", "Sağ Arka", "Sol Ön", "Sağ Ön")
            val points = listOf(left to top, right to top, left to bottom, right to bottom)
            val colors = listOf(green, Color.rgb(255,190,25), blue, Color.rgb(190,90,255))
            p.textSize = dp(12).toFloat()
            p.typeface = Typeface.DEFAULT_BOLD
            points.forEachIndexed { i, pt ->
                p.color = colors[i]
                canvas.drawCircle(pt.first, pt.second, dp(7).toFloat(), p)
                p.color = white
                p.textAlign = if (i % 2 == 0) Paint.Align.LEFT else Paint.Align.RIGHT
                val x = if (i % 2 == 0) pt.first - dp(2) else pt.first + dp(2)
                val y = if (i < 2) pt.second - dp(12) else pt.second + dp(24)
                canvas.drawText(labels[i], x, y, p)
                p.textSize = dp(11).toFloat()
                canvas.drawText(String.format(Locale("tr", "TR"), "%.1f mm", cornerValues[i]), x, y + dp(15), p)
                p.textSize = dp(12).toFloat()
            }
            val phoneW = w * .25f
            val phone = RectF(w/2 - phoneW/2, top - dp(10), w/2 + phoneW/2, top + dp(18))
            p.color = Color.rgb(125, 157, 195)
            canvas.drawRoundRect(phone, dp(7).toFloat(), dp(7).toFloat(), p)
            p.color = navy
            canvas.drawRoundRect(RectF(phone.left + dp(4), phone.top + dp(4), phone.right - dp(4), phone.bottom - dp(4)), dp(4).toFloat(), dp(4).toFloat(), p)
            p.color = blue
            p.strokeWidth = dp(2).toFloat()
            p.style = Paint.Style.STROKE
            canvas.drawLine(w/2, phone.bottom + dp(4), w/2, bottom - dp(4), p)
            p.style = Paint.Style.FILL
            p.color = white
            p.textAlign = Paint.Align.CENTER
            p.textSize = dp(11).toFloat()
            canvas.drawText("TELEFON • ARKA ORTA", w/2, top - dp(23).toFloat(), p)
            canvas.drawText("ÖN TARAF", w/2, h - dp(12).toFloat(), p)
            p.color = muted
            p.textSize = dp(10).toFloat()
            canvas.drawText(String.format(Locale("tr", "TR"), "%.0f cm", readCm(widthInput, 100.0)), w/2, top + dp(39), p)
            canvas.save()
            canvas.rotate(90f, right + dp(18).toFloat(), (top + bottom)/2)
            canvas.drawText(String.format(Locale("tr", "TR"), "%.0f cm", readCm(depthInput, 40.0)), right + dp(18).toFloat(), (top + bottom)/2, p)
            canvas.restore()
        }
    }
}
