package com.knightonnatasha.yt

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import com.knightonnatasha.yt.Ui.addGap
import com.knightonnatasha.yt.Ui.button
import com.knightonnatasha.yt.Ui.card
import com.knightonnatasha.yt.Ui.column
import com.knightonnatasha.yt.Ui.dp
import com.knightonnatasha.yt.Ui.label
import com.knightonnatasha.yt.Ui.row

/** หน้าแรก: นาฬิกา ดูต่อ และทางลัด */
@SuppressLint("ViewConstructor")
class HomeView(context: Context, private val store: Store, private val open: (String) -> Unit) : ScrollView(context) {
    private val content = context.column(20)

    init {
        setBackgroundColor(Ui.BG)
        isFillViewport = true
        addView(content)
    }

    fun setInsets(l: Int, t: Int, r: Int, b: Int) {
        val p = context.dp(20)
        content.setPadding(p + l, p + t, p + r, p + b)
    }

    fun refresh() {
        content.removeAllViews()
        content.addView(TextClock(context).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 40f
            setTextColor(Ui.TEXT)
        })
        store.watched?.let { w ->
            val at = if (w.seconds >= 5) " · ค้างที่ %d:%02d".format(w.seconds / 60, w.seconds % 60) else ""
            content.addGap(context.button("ดูต่อ: ${w.title}$at", true) { open(Links.resume(w.url, w.seconds)) }.apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, 10)
        }
        val columns = if (resources.configuration.screenWidthDp >= 600) 3 else 2
        store.shortcuts.chunked(columns).forEach { items ->
            val r = context.row()
            items.forEachIndexed { i, s -> r.addGap(tile(s), 0, 1f, if (i == 0) 0 else 10) }
            repeat(columns - items.size) { r.addGap(android.widget.Space(context), 0, 1f, 10) }
            content.addGap(r, 10)
        }
    }

    private fun tile(s: Shortcut) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(76)
        setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        background = context.card()
        isClickable = true
        isFocusable = true
        contentDescription = s.title
        setOnClickListener { open(s.url) }
        for (v in listOf(context.label(s.title, 18f, Ui.TEXT, true), context.label(Links.hostLabel(s.url), 13f, Ui.MUTED))) {
            v.maxLines = 1
            v.ellipsize = TextUtils.TruncateAt.END
            addView(v)
        }
    }
}
