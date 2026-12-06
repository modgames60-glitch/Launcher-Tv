package com.tizenlike.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private val BG = Color.parseColor("#0A0E1A")
private val PANEL = Color.parseColor("#1C2233")
private val DIM = Color.parseColor("#9AA3B8")

/** Ícones desenhados em código (grade 24x24). */
private class IconView(ctx: Context, val kind: Int, var tint: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        c.save()
        c.scale(s, s)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = tint
        when (kind) {
            0 -> { // perfil
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#2ECC71")
                c.drawCircle(12f, 12f, 11f, p)
                p.color = Color.WHITE
                c.drawCircle(12f, 9f, 3.5f, p)
                c.drawArc(RectF(6f, 16f, 18f, 28f), 180f, 180f, true, p)
            }
            1 -> { // busca
                c.drawCircle(10.5f, 10.5f, 6f, p)
                c.drawLine(15f, 15f, 21f, 21f, p)
            }
            2 -> { // daily+
                p.style = Paint.Style.FILL
                c.drawCircle(8f, 8f, 4.5f, p); c.drawCircle(16f, 8f, 4.5f, p)
                c.drawCircle(8f, 16f, 4.5f, p); c.drawCircle(16f, 16f, 4.5f, p)
            }
            3 -> { // jogos
                c.drawRoundRect(RectF(3f, 7f, 21f, 18f), 5f, 5f, p)
                c.drawLine(7f, 12.5f, 11f, 12.5f, p)
                c.drawLine(9f, 10.5f, 9f, 14.5f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(16f, 12.5f, 1.4f, p)
            }
            4 -> { // início
                val h = Path()
                h.moveTo(3f, 12f); h.lineTo(12f, 4f); h.lineTo(21f, 12f)
                c.drawPath(h, p)
                val b = Path()
                b.moveTo(5.5f, 10.5f); b.lineTo(5.5f, 20f); b.lineTo(18.5f, 20f); b.lineTo(18.5f, 10.5f)
                c.drawPath(b, p)
            }
            5 -> { // dispositivos
                c.drawRoundRect(RectF(3f, 4f, 21f, 15f), 2f, 2f, p)
                c.drawLine(8f, 20f, 16f, 20f, p)
                c.drawLine(12f, 15f, 12f, 20f, p)
            }
            6 -> { // engrenagem
                c.drawCircle(12f, 12f, 3f, p)
                c.drawCircle(12f, 12f, 7f, p)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(
                        (12 + 7 * Math.cos(a)).toFloat(), (12 + 7 * Math.sin(a)).toFloat(),
                        (12 + 10 * Math.cos(a)).toFloat(), (12 + 10 * Math.sin(a)).toFloat(), p
                    )
                }
            }
            else -> { // privacidade (escudo)
                val sh = Path()
                sh.moveTo(12f, 3f); sh.lineTo(19.5f, 6f); sh.lineTo(19.5f, 12f)
                sh.cubicTo(19.5f, 16.5f, 16f, 20f, 12f, 21.5f)
                sh.cubicTo(8f, 20f, 4.5f, 16.5f, 4.5f, 12f)
                sh.lineTo(4.5f, 6f); sh.close()
                p.color = Color.parseColor("#2ECC71")
                c.drawPath(sh, p)
            }
        }
        c.restore()
    }
}

class MainActivity : Activity() {

    private class App(
        val label: String, val pkg: String, val comp: ComponentName,
        val game: Boolean, val icon: Drawable, val banner: Drawable?
    )

    private class Side(val page: Int, val icon: IconView, val text: TextView)

    private var apps = listOf<App>()
    private val sides = ArrayList<Side>()
    private lateinit var root: FrameLayout
    private lateinit var content: FrameLayout
    private lateinit var side: LinearLayout
    private var popup: View? = null
    private var popupOwner: View? = null
    private var expanded = false
    private var page = 0 // 0 início, 1 busca, 2 daily+, 3 jogos
    private var tab = 0
    private var query = ""
    private var firstTile: View? = null
    private val tabViews = ArrayList<View>()
    private val prefs by lazy { getSharedPreferences("tv", Context.MODE_PRIVATE) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun c(s: String) = Color.parseColor(s)

    // ---------- dados ----------

    private fun loadApps() {
        val pm = packageManager
        fun q(cat: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0)
        val seen = HashSet<String>()
        val out = ArrayList<App>()
        for (ri in q(Intent.CATEGORY_LEANBACK_LAUNCHER) + q(Intent.CATEGORY_LAUNCHER)) {
            val ai = ri.activityInfo
            if (ai.packageName == packageName || !seen.add(ai.packageName)) continue
            val game = (ai.applicationInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            val banner = try { ai.loadBanner(pm) } catch (e: Exception) { null }
            out.add(App(ri.loadLabel(pm).toString(), ai.packageName, ComponentName(ai.packageName, ai.name), game, ri.loadIcon(pm), banner))
        }
        apps = out.sortedBy { it.label.lowercase() }
    }

    private fun list(key: String) = (prefs.getString(key, "") ?: "").split("|").filter { it.isNotEmpty() }
    private fun recents() = list("recents")
    private fun favs() = list("favs")

    private fun launch(a: App) {
        val i = Intent(Intent.ACTION_MAIN).setComponent(a.comp)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try { startActivity(i) } catch (e: Exception) { return }
        val r = recents().toMutableList()
        r.remove(a.pkg); r.add(0, a.pkg)
        prefs.edit().putString("recents", r.take(10).joinToString("|")).apply()
    }

    private fun toggleFav(a: App) {
        val f = favs().toMutableList()
        val added = if (f.contains(a.pkg)) { f.remove(a.pkg); false } else { f.add(a.pkg); true }
        prefs.edit().putString("favs", f.joinToString("|")).apply()
        Toast.makeText(this, if (added) "${a.label} fixado em Daily+" else "${a.label} removido de Daily+", Toast.LENGTH_SHORT).show()
    }

    private fun openSettings(action: String) {
        for (act in listOf(action, Settings.ACTION_SETTINGS)) {
            try { startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { }
        }
        Toast.makeText(this, "Não foi possível abrir as configurações", Toast.LENGTH_SHORT).show()
    }

    // ---------- helpers de UI ----------

    private fun rounded(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r }

    private fun focusBg(r: Float, fill: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
            setColor(fill); cornerRadius = r; setStroke(dp(3), Color.WHITE)
        })
        addState(intArrayOf(), rounded(fill, r))
    }

    private fun makeFocusable(v: View, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
        v.isFocusable = true
        v.isClickable = true
        v.setOnClickListener { onClick() }
        if (onLong != null) v.setOnLongClickListener { onLong(); true }
        v.setOnFocusChangeListener { view, f ->
            val s = if (f) 1.08f else 1f
            view.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
    }

    private fun lbl(t: String) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(88), dp(20), 0, dp(6))
    }

    private fun hRow(items: List<View>): View {
        val l = LinearLayout(this)
        items.forEach { l.addView(it) }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(80), dp(6), dp(24), dp(6))
            addView(l)
        }
    }

    private fun appTile(a: App, w: Int, h: Int, wide: Boolean, labeled: Boolean): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
        }
        val frame = FrameLayout(this).apply {
            background = focusBg(dp(14).toFloat(), PANEL)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val useBanner = wide && a.banner != null
        val iv = ImageView(this).apply {
            setImageDrawable(if (useBanner) a.banner else a.icon)
            scaleType = if (useBanner) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            if (!useBanner) setPadding(dp(8), dp(8), dp(8), dp(8))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(11).toFloat()) }
            }
            clipToOutline = true
        }
        frame.addView(iv, FrameLayout.LayoutParams(w, h))
        col.addView(frame, LinearLayout.LayoutParams(w + dp(6), h + dp(6)))
        if (labeled) col.addView(TextView(this).apply {
            text = a.label; setTextColor(DIM); textSize = 11f; maxLines = 1
            ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }, LinearLayout.LayoutParams(w + dp(6), WRAP))
        makeFocusable(frame, { launch(a) }, { toggleFav(a) })
        if (firstTile == null) firstTile = frame
        return col
    }

    private fun moreTile(): View {
        val col = LinearLayout(this).apply { setPadding(dp(7), dp(6), dp(7), dp(6)) }
        val f = FrameLayout(this).apply { background = focusBg(dp(14).toFloat(), PANEL) }
        f.addView(TextView(this).apply {
            text = "Todos"; setTextColor(Color.WHITE); textSize = 11f; gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        makeFocusable(f, { tab = 1; showPage(0, true) })
        col.addView(f, LinearLayout.LayoutParams(dp(70), dp(70)))
        return col
    }

    private fun today() = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR"))
        .format(Date()).replaceFirstChar { it.uppercase() }

    private fun hero(sub: String, title: String, colors: IntArray, tabs: Boolean): View {
        val f = FrameLayout(this)
        f.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
        f.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.TRANSPARENT, BG))
        }, FrameLayout.LayoutParams(MATCH, dp(100), Gravity.BOTTOM))
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(88), 0, 0, dp(34))
        }
        t.addView(TextView(this).apply { text = sub; setTextColor(c("#CFD6EA")); textSize = 13f })
        t.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 40f; typeface = Typeface.DEFAULT_BOLD })
        f.addView(t, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START))
        if (tabs) {
            val row = LinearLayout(this)
            listOf("Descobrir", "Aplicativos").forEachIndexed { i, name ->
                val sel = i == tab
                val tv = TextView(this).apply {
                    text = name; textSize = 13f
                    setTextColor(if (sel) c("#101522") else Color.WHITE)
                    setPadding(dp(18), dp(8), dp(18), dp(8))
                    background = focusBg(dp(20).toFloat(), if (sel) Color.WHITE else c("#55000000"))
                }
                makeFocusable(tv, { tab = i; showPage(0, true) })
                tabViews.add(tv)
                row.addView(tv, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(5), 0, dp(5), 0) })
            }
            f.addView(row, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
                rightMargin = dp(40); bottomMargin = dp(36)
            })
        }
        return f
    }

    // ---------- páginas ----------

    private fun discover(col: LinearLayout) {
        val rec = recents().mapNotNull { pk -> apps.find { it.pkg == pk } }.ifEmpty { apps.take(6) }
        col.addView(lbl("Recentes"))
        col.addView(hRow(rec.map { appTile(it, dp(200), dp(112), true, true) }))
        col.addView(lbl("Aplicativos"))
        col.addView(hRow(apps.take(14).map { appTile(it, dp(64), dp(64), false, false) } + moreTile()))
        val fv = favs().mapNotNull { pk -> apps.find { it.pkg == pk } }
        if (fv.isNotEmpty()) {
            col.addView(lbl("Favoritos"))
            col.addView(hRow(fv.map { appTile(it, dp(200), dp(112), true, true) }))
        }
    }

    private fun gridSection(col: LinearLayout, title: String, list: List<App>) {
        col.addView(lbl(title))
        val g = GridLayout(this).apply { columnCount = 8 }
        list.forEach { g.addView(appTile(it, dp(64), dp(64), false, true)) }
        col.addView(LinearLayout(this).apply {
            setPadding(dp(80), dp(6), dp(24), dp(6))
            addView(g)
        })
    }

    private fun buildScroll() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(40)) }
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) }
        val hp = LinearLayout.LayoutParams(MATCH, dp(250))
        when (page) {
            0 -> {
                col.addView(hero(today(), "Início", intArrayOf(c("#3A2A6B"), c("#1B3A6B"), c("#0B1A30")), true), hp)
                if (tab == 0) discover(col) else gridSection(col, "Todos os aplicativos", apps)
            }
            2 -> {
                col.addView(hero("Seus apps fixados", "Daily+", intArrayOf(c("#3D5AFE"), c("#6A3DE8"), c("#1B2A52")), false), hp)
                val fv = favs().mapNotNull { pk -> apps.find { it.pkg == pk } }
                if (fv.isNotEmpty()) {
                    col.addView(lbl("Favoritos"))
                    col.addView(hRow(fv.map { appTile(it, dp(200), dp(112), true, true) }))
                }
                gridSection(col, "Segure OK sobre um app para fixar ou remover", apps)
            }
            else -> {
                col.addView(hero("Jogue seus games favoritos", "Gaming Hub", intArrayOf(c("#4B1D8C"), c("#1A1A6B"), c("#0B0F2A")), false), hp)
                val g = apps.filter { it.game }
                if (g.isEmpty()) col.addView(lbl("Nenhum jogo encontrado")) else gridSection(col, "Seus jogos", g)
            }
        }
        content.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun buildSearch() {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(96), dp(36), dp(40), dp(20)) }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(IconView(this, 1, Color.WHITE), LinearLayout.LayoutParams(dp(30), dp(30)))
        val qv = TextView(this).apply { textSize = 26f; setPadding(dp(14), 0, 0, 0) }
        bar.addView(qv)
        wrap.addView(bar)

        val results = GridLayout(this).apply { columnCount = 5 }
        fun refresh() {
            qv.text = if (query.isEmpty()) "Buscar aplicativos" else query
            qv.setTextColor(if (query.isEmpty()) DIM else Color.WHITE)
            results.removeAllViews()
            if (query.isNotEmpty()) {
                val old = firstTile
                apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
                    .forEach { results.addView(appTile(it, dp(72), dp(72), false, true)) }
                firstTile = old
            }
        }

        fun key(label: String, w: Int, onClick: () -> Unit): View {
            val tv = TextView(this).apply {
                text = label; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 16f
                background = focusBg(dp(8).toFloat(), PANEL)
            }
            makeFocusable(tv, onClick)
            if (firstTile == null) firstTile = tv
            tv.layoutParams = LinearLayout.LayoutParams(w, dp(42)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
            return tv
        }

        val kb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        "abcdefghijklmnopqrstuvwxyz0123456789".chunked(9).forEach { r ->
            val row = LinearLayout(this)
            r.forEach { ch -> row.addView(key(ch.toString(), dp(42)) { query += ch; refresh() }) }
            kb.addView(row)
        }
        val last = LinearLayout(this)
        last.addView(key("espaço", dp(132)) { if (query.isNotEmpty()) { query += " "; refresh() } })
        last.addView(key("apagar", dp(132)) { if (query.isNotEmpty()) { query = query.dropLast(1); refresh() } })
        kb.addView(last)

        val body = LinearLayout(this).apply { setPadding(0, dp(24), 0, 0) }
        body.addView(kb, LinearLayout.LayoutParams(WRAP, WRAP))
        val rs = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(results) }
        body.addView(rs, LinearLayout.LayoutParams(0, MATCH, 1f).apply { leftMargin = dp(40) })
        wrap.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        content.addView(wrap, FrameLayout.LayoutParams(MATCH, MATCH))
        refresh()
    }

    private fun showPage(p: Int, focusTab: Boolean = false) {
        closePopup(false)
        page = p
        firstTile = null
        tabViews.clear()
        content.removeAllViews()
        if (p == 1) buildSearch() else buildScroll()
        updateSide()
        content.post {
            val target = if (focusTab && tab < tabViews.size && p == 0) tabViews[tab] else firstTile
            target?.requestFocus()
        }
    }

    // ---------- barra lateral ----------

    private fun styleSide(s: Side, focused: Boolean) {
        val sel = s.page == page && s.page >= 0
        val parent = s.icon.parent as View
        parent.background = if (focused) rounded(c("#E8ECF7"), dp(12).toFloat()) else null
        s.text.setTextColor(if (focused) c("#101522") else if (sel) Color.WHITE else DIM)
        if (s.icon.kind != 0 && s.icon.kind != 7) s.icon.tint = if (focused) c("#101522") else if (sel) Color.WHITE else DIM
        s.icon.invalidate()
    }

    private fun updateSide() = sides.forEach { styleSide(it, it.icon.parent.let { r -> (r as View).isFocused }) }

    private fun buildSide() {
        side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(28), dp(8), dp(20)) }
        fun add(kind: Int, label: String, pg: Int, act: ((View) -> Unit)? = null) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
            }
            val ic = IconView(this, kind, DIM)
            val tx = TextView(this).apply {
                text = label; textSize = 13f; maxLines = 1; visibility = View.GONE
                setPadding(dp(14), 0, dp(8), 0)
            }
            row.addView(ic, LinearLayout.LayoutParams(dp(22), dp(22)))
            row.addView(tx)
            val s = Side(pg, ic, tx)
            sides.add(s)
            row.isFocusable = true
            row.isClickable = true
            row.setOnClickListener { if (pg >= 0) showPage(pg) else act?.invoke(row) }
            row.setOnFocusChangeListener { _, f -> styleSide(s, f) }
            side.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        }
        add(0, "Perfil", -1)
        add(1, "Busca", 1)
        add(2, "Daily+", 2)
        add(3, "Jogos", 3)
        add(4, "Início", 0)
        side.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        add(5, "Dispositivos Conectados", -1) { r ->
            showPopup(r, listOf(
                Triple("Bluetooth", 5, Settings.ACTION_BLUETOOTH_SETTINGS),
                Triple("Wi-Fi", 5, Settings.ACTION_WIFI_SETTINGS),
                Triple("Armazenamento", 5, Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                Triple("Ajuda", 5, Settings.ACTION_SETTINGS)
            ))
        }
        add(6, "Configurações", -1) { r ->
            showPopup(r, listOf(
                Triple("Todas as Configurações", 6, Settings.ACTION_SETTINGS),
                Triple("Som", 6, Settings.ACTION_SOUND_SETTINGS),
                Triple("Tela", 6, Settings.ACTION_DISPLAY_SETTINGS),
                Triple("Rede", 6, Settings.ACTION_WIFI_SETTINGS),
                Triple("Bluetooth", 5, Settings.ACTION_BLUETOOTH_SETTINGS),
                Triple("Aplicativos", 6, Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)
            ))
        }
        add(7, "Opções de Privacidade", -1) { openSettings(Settings.ACTION_PRIVACY_SETTINGS) }
    }

    private fun setExpanded(e: Boolean) {
        if (e == expanded) return
        expanded = e
        sides.forEach { it.text.visibility = if (e) View.VISIBLE else View.GONE }
        side.background = if (e) rounded(c("#F2111623"), 0f) else null
        side.layoutParams = FrameLayout.LayoutParams(if (e) dp(230) else dp(64), MATCH)
    }

    private fun isInSide(v: View): Boolean {
        var x: View? = v
        while (x != null) {
            if (x === side) return true
            x = x.parent as? View
        }
        return false
    }

    // ---------- pop-ups (dispositivos / configurações rápidas) ----------

    private fun showPopup(owner: View, items: List<Triple<String, Int, String>>) {
        closePopup(false)
        popupOwner = owner
        val panel = LinearLayout(this).apply {
            background = rounded(c("#F01C2233"), dp(18).toFloat())
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val g = GridLayout(this).apply { columnCount = 2 }
        var first: View? = null
        items.forEach { (label, kind, action) ->
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = focusBg(dp(12).toFloat(), c("#2A3148"))
                setPadding(dp(8), dp(10), dp(8), dp(10))
            }
            t.addView(IconView(this, kind, Color.WHITE), LinearLayout.LayoutParams(dp(22), dp(22)))
            t.addView(TextView(this).apply {
                text = label; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(6) })
            makeFocusable(t, { closePopup(false); openSettings(action) })
            val lp = GridLayout.LayoutParams().apply {
                width = dp(118); height = dp(72); setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            g.addView(t, lp)
            if (first == null) first = t
        }
        panel.addView(g)
        root.addView(panel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = dp(236); bottomMargin = dp(60)
        })
        popup = panel
        first?.requestFocus()
    }

    private fun closePopup(restore: Boolean) {
        popup?.let { root.removeView(it) }
        popup = null
        if (restore) popupOwner?.requestFocus()
    }

    // ---------- ciclo de vida ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        root = FrameLayout(this).apply { setBackgroundColor(BG) }
        content = FrameLayout(this)
        root.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        buildSide()
        root.addView(side, FrameLayout.LayoutParams(dp(64), MATCH))
        setContentView(root)
        root.viewTreeObserver.addOnGlobalFocusChangeListener { _, nf ->
            setExpanded(nf != null && isInSide(nf))
        }
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        showPage(page)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) { tab = 0; query = ""; showPage(0) }
    }

    @Deprecated("Home não deve fechar o launcher")
    override fun onBackPressed() {
        if (popup != null) closePopup(true)
    }
}
