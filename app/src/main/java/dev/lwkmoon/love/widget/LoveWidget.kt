package dev.lwkmoon.love.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import dev.lwkmoon.love.LoveApp
import dev.lwkmoon.love.MainActivity
import dev.lwkmoon.love.R
import dev.lwkmoon.love.core.LoveState
import dev.lwkmoon.love.core.Stroke
import java.util.Date

/** The last drawing or photo you shared, on the home screen. */
class LoveWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { m.updateAppWidget(it, views(c)) }

    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            m.getAppWidgetIds(ComponentName(c, LoveWidget::class.java)).forEach { m.updateAppWidget(it, views(c)) }
        }

        private fun views(c: Context): RemoteViews {
            val app = c.applicationContext as LoveApp
            val s = app.engine.value?.takeIf { !it.isDemo }?.state?.value
            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            val picture = s?.let { picture(it) { id -> app.store.photo(id).path } }
            v.setImageViewBitmap(R.id.picture, picture ?: empty())
            val at = s?.let { maxOf(it.canvasAt, it.photo?.at ?: 0) } ?: 0
            v.setTextViewText(R.id.caption, when {
                s?.partner == null -> "Your sky is waiting"
                picture == null -> "Draw something for ${s.partner.name}"
                else -> "${s.partner.name} & you, ${DateFormat.getTimeFormat(c).format(Date(at))}"
            })
            v.setViewVisibility(R.id.caption, View.VISIBLE)
            return v
        }

        fun picture(s: LoveState, path: (String) -> String): Bitmap? {
            val p = s.photo
            if (p != null && (s.canvas.isEmpty() || p.at > s.canvasAt)) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path(p.value), o)
                val b = BitmapFactory.decodeFile(path(p.value), BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(o.outWidth, o.outHeight) / 480) }) ?: return null
                return rounded(b)
            }
            return if (s.canvas.isEmpty()) null else drawing(s.canvas, 540)
        }

        fun drawing(strokes: List<Stroke>, w: Int): Bitmap {
            val h = w * 4 / 3
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            val clip = Path().apply { addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), w * .08f, w * .08f, Path.Direction.CW) }
            c.clipPath(clip); c.drawColor(PAPER)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            val k = w / 10_000f
            for (s in strokes) {
                paint.color = INKS.getOrElse(s.color) { INKS[0] }
                val p = path(s.pts, k)
                for ((wider, alpha) in GLOW) { paint.strokeWidth = s.width * k * wider; paint.alpha = (alpha * 255).toInt(); c.drawPath(p, paint) }
            }
            return b
        }

        fun path(p: List<Int>, k: Float) = Path().apply {
            if (p.size < 2) return@apply
            moveTo(p[0] * k, p[1] * k)
            if (p.size < 6) lineTo(p[p.size - 2] * k + .1f, p[p.size - 1] * k)
            else {
                for (i in 2 until p.size - 3 step 2)
                    quadTo(p[i] * k, p[i + 1] * k, (p[i] + p[i + 2]) / 2f * k, (p[i + 1] + p[i + 3]) / 2f * k)
                lineTo(p[p.size - 2] * k, p[p.size - 1] * k)
            }
        }

        private fun rounded(src: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val r = minOf(src.width, src.height) * .08f
            Canvas(out).drawRoundRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), r, r,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
            return out
        }

        private fun empty() = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawCircle(180f, 180f, 110f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2B469.toInt() })
        }

        const val PAPER = 0xFF0E0C10.toInt()
        /** How much wider and how strong each pass of a line is, so it looks like light. */
        val GLOW = listOf(3.4f to .10f, 2f to .20f, 1f to 1f)
        /** Gold, rose, mauve, sky, sage, cream. */
        val INKS = intArrayOf(0xFFF2B469.toInt(), 0xFFE58E7C.toInt(), 0xFFB891AC.toInt(), 0xFF8FB0D2.toInt(), 0xFF9DBB92.toInt(), 0xFFF6EADA.toInt())
    }
}
