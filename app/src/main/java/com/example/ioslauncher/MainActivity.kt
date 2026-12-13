package com.example.ioslauncher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class MainActivity : Activity() {

    data class AppItem(val label: String, val pkg: String, val cn: ComponentName, val icon: Bitmap)

    private val cols = 4
    private val rows = 6
    private lateinit var pager: ViewPager2
    private lateinit var dots: LinearLayout
    private lateinit var dock: LinearLayout
    private var pageCount = 0

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        pager = ViewPager2(this)
        root.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = LinearLayout(this).apply { gravity = Gravity.CENTER }
        root.addView(dots, LinearLayout.LayoutParams(-1, dp(24)))

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(12), dp(8), dp(12))
            background = GradientDrawable().apply {
                setColor(0x55FFFFFF)
                cornerRadius = dp(32).toFloat()
            }
        }
        val lp = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(4), dp(12), dp(12)) }
        root.addView(dock, lp)
        setContentView(root)

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = updateDots(position)
        })
        loadApps()
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (::pager.isInitialized) pager.setCurrentItem(0, true)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // как на домашнем экране: назад не закрывает лаунчер
        if (::pager.isInitialized) pager.setCurrentItem(0, true)
    }

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val size = dp(64)
            val all = pm.queryIntentActivities(q, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    AppItem(
                        it.loadLabel(pm).toString(),
                        it.activityInfo.packageName,
                        ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                        IconStyler.style(it.loadIcon(pm), size)
                    )
                }
                .sortedBy { it.label.lowercase() }

            val dockIntents = listOf(
                Intent(Intent.ACTION_DIAL),
                Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
                Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            )
            val dockApps = dockIntents.mapNotNull { i ->
                val pkg = pm.resolveActivity(i, 0)?.activityInfo?.packageName
                all.firstOrNull { it.pkg == pkg }
            }.distinctBy { it.pkg }.take(4)

            val grid = all.filter { a -> dockApps.none { it.pkg == a.pkg } }
            val pages = grid.chunked(cols * rows)

            runOnUiThread {
                val keep = pager.currentItem
                pager.adapter = PagesAdapter(pages)
                pageCount = pages.size
                if (keep < pageCount) pager.setCurrentItem(keep, false)
                dock.removeAllViews()
                dockApps.forEach { dock.addView(cell(it, false), LinearLayout.LayoutParams(0, -2, 1f)) }
                updateDots(pager.currentItem)
            }
        }.start()
    }

    private fun updateDots(sel: Int) {
        dots.removeAllViews()
        if (pageCount < 2) return
        for (i in 0 until pageCount) {
            val v = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i == sel) Color.WHITE else 0x66FFFFFF)
                }
            }
            dots.addView(v, LinearLayout.LayoutParams(dp(7), dp(7)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
    }

    private fun cell(app: AppItem, label: Boolean): View {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
            setOnClickListener {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(app.cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
            }
        }
        l.addView(ImageView(this).apply { setImageBitmap(app.icon) }, LinearLayout.LayoutParams(dp(60), dp(60)))
        if (label) {
            l.addView(TextView(this).apply {
                text = app.label
                textSize = 11f
                setTextColor(Color.WHITE)
                setShadowLayer(4f, 0f, 1f, 0xAA000000.toInt())
                typeface = Typeface.DEFAULT
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        return l
    }

    inner class PagesAdapter(private val pages: List<List<AppItem>>) :
        RecyclerView.Adapter<PagesAdapter.VH>() {
        inner class VH(val grid: GridLayout) : RecyclerView.ViewHolder(grid)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val g = GridLayout(this@MainActivity).apply {
                columnCount = cols
                rowCount = rows
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                setPadding(dp(8), dp(16), dp(8), 0)
            }
            return VH(g)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            h.grid.removeAllViews()
            pages[position].forEachIndexed { idx, app ->
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(idx / cols, GridLayout.START, 1f),
                    GridLayout.spec(idx % cols, GridLayout.FILL, 1f)
                ).apply { width = 0; height = ViewGroup.LayoutParams.WRAP_CONTENT }
                h.grid.addView(cell(app, true), lp)
            }
        }

        override fun getItemCount() = pages.size
    }
}
