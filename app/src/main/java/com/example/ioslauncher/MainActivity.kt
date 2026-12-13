package com.example.ioslauncher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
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
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class MainActivity : Activity() {

    data class AppItem(val label: String, val pkg: String, val cn: ComponentName, val icon: Bitmap)

    private val cols = 4
    private val rows = 6
    private val reqBind = 1
    private val reqConfig = 2

    private lateinit var pager: ViewPager2
    private lateinit var dots: LinearLayout
    private lateinit var dock: LinearLayout
    private var pageCount = 1
    private var firstLoad = true

    private lateinit var host: AppWidgetHost
    private lateinit var awm: AppWidgetManager
    private lateinit var widgetPage: ScrollView
    private lateinit var widgetList: LinearLayout
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = AppWidgetHost(this, 1024)
        awm = AppWidgetManager.getInstance(this)
        buildWidgetPage()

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

    override fun onStart() {
        super.onStart()
        host.startListening()
    }

    override fun onStop() {
        super.onStop()
        host.stopListening()
    }

    override fun onResume() {
        super.onResume()
        loadApps()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        goHome()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()

    private fun goHome() {
        if (::pager.isInitialized && pageCount > 1) pager.setCurrentItem(1, true)
    }

    // ---------- Виджеты ----------

    private fun prefs() = getSharedPreferences("widgets", MODE_PRIVATE)

    private fun savedIds(): List<Int> =
        (prefs().getString("ids", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }

    private fun saveIds(l: List<Int>) = prefs().edit().putString("ids", l.joinToString(",")).apply()

    private fun pill(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply {
            setColor(0x55FFFFFF)
            cornerRadius = dp(20).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun buildWidgetPage() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        box.addView(TextView(this).apply {
            text = "Виджеты"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 1f, 0xAA000000.toInt())
        })
        widgetList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(widgetList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        box.addView(pill("+ Добавить виджет") { showPicker() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        box.addView(pill("Удалить виджет") { showRemove() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        widgetPage = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(-1, -1)
            addView(box)
        }
        savedIds().forEach { addWidgetView(it) }
    }

    private fun addWidgetView(id: Int) {
        val info = awm.getAppWidgetInfo(id)
        if (info == null) {
            saveIds(savedIds() - id)
            return
        }
        val hv = host.createView(applicationContext, id, info)
        hv.tag = id
        val h = maxOf(info.minHeight, dp(110))
        widgetList.addView(hv, LinearLayout.LayoutParams(-1, h).apply { setMargins(0, dp(8), 0, dp(8)) })
    }

    private fun showPicker() {
        val providers = awm.installedProviders.sortedBy { it.loadLabel(packageManager).lowercase() }
        val names = providers.map { "${it.loadLabel(packageManager)} (${it.provider.packageName})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выберите виджет")
            .setItems(names) { _, i -> startAdd(providers[i]) }
            .show()
    }

    private fun showRemove() {
        val ids = savedIds().filter { awm.getAppWidgetInfo(it) != null }
        if (ids.isEmpty()) return
        val names = ids.map { awm.getAppWidgetInfo(it).loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Какой виджет удалить?")
            .setItems(names) { _, i ->
                val id = ids[i]
                host.deleteAppWidgetId(id)
                saveIds(savedIds() - id)
                for (k in widgetList.childCount - 1 downTo 0) {
                    if (widgetList.getChildAt(k).tag == id) widgetList.removeViewAt(k)
                }
            }
            .show()
    }

    private fun startAdd(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        if (awm.bindAppWidgetIdIfAllowed(id, info.provider)) {
            afterBind()
        } else {
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            startActivityForResult(i, reqBind)
        }
    }

    private fun afterBind() {
        val info = pendingInfo ?: return
        if (info.configure != null) {
            host.startAppWidgetConfigureActivityForResult(this, pendingId, 0, reqConfig, null)
        } else {
            finishAdd()
        }
    }

    private fun finishAdd() {
        if (pendingId == -1) return
        saveIds(savedIds() + pendingId)
        addWidgetView(pendingId)
        pendingId = -1
        pager.setCurrentItem(0, true)
    }

    private fun cancelPending() {
        if (pendingId != -1) host.deleteAppWidgetId(pendingId)
        pendingId = -1
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            reqBind -> if (resultCode == RESULT_OK) afterBind() else cancelPending()
            reqConfig -> if (resultCode == RESULT_OK) finishAdd() else cancelPending()
        }
    }

    // ---------- Приложения ----------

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
                pageCount = pages.size + 1
                if (firstLoad) {
                    firstLoad = false
                    if (pageCount > 1) pager.setCurrentItem(1, false)
                } else if (keep < pageCount) {
                    pager.setCurrentItem(keep, false)
                }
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
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
        return l
    }

    inner class PagesAdapter(private val pages: List<List<AppItem>>) :
        RecyclerView.Adapter<PagesAdapter.VH>() {
        inner class VH(val v: View) : RecyclerView.ViewHolder(v)

        override fun getItemViewType(position: Int) = if (position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            if (viewType == 0) {
                (widgetPage.parent as? ViewGroup)?.removeView(widgetPage)
                return VH(widgetPage)
            }
            val g = GridLayout(this@MainActivity).apply {
                columnCount = cols
                rowCount = rows
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                setPadding(dp(8), dp(16), dp(8), 0)
            }
            return VH(g)
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            if (position == 0) return
            val grid = h.v as GridLayout
            grid.removeAllViews()
            pages[position - 1].forEachIndexed { idx, app ->
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(idx / cols, GridLayout.START, 1f),
                    GridLayout.spec(idx % cols, GridLayout.FILL, 1f)
                ).apply { width = 0; height = ViewGroup.LayoutParams.WRAP_CONTENT }
                grid.addView(cell(app, true), lp)
            }
        }

        override fun getItemCount() = pages.size + 1
    }
}
