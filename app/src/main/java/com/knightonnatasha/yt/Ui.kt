package com.knightonnatasha.yt

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    val BG = Color.parseColor("#0B1220")
    val CARD = Color.parseColor("#18243A")
    val ACCENT = Color.parseColor("#4FD1C5")
    val TEXT = Color.parseColor("#F3F6FB")
    val MUTED = Color.parseColor("#A6B3C8")

    fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    fun Context.label(text: String, sp: Float = 16f, color: Int = TEXT, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = sp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun Context.button(text: String, primary: Boolean = false, onClick: () -> Unit) =
        label(text, 16f, if (primary) BG else TEXT, true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(52)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            background = card(if (primary) ACCENT else CARD)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    fun Context.card(color: Int = CARD) = RippleDrawable(
        ColorStateList.valueOf(Color.argb(60, 255, 255, 255)),
        GradientDrawable().apply { setColor(color); cornerRadius = dp(14).toFloat() }, null,
    )

    fun Context.column(pad: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
    }

    fun Context.row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    /** พิมพ์ในหน้าเว็บที่วาดผ่านจอเสมือนไม่ได้ จึงมีช่องค้นหาของแอพเอง */
    fun Activity.askSearch(onUrl: (String) -> Unit) {
        val input = EditText(this).apply {
            hint = "ชื่อเพลง คำค้น หรือลิงก์"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val dialog = AlertDialog.Builder(this).setTitle("ค้นหาใน YouTube").setView(input)
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("ค้นหา") { _, _ -> Links.fromInput(input.text.toString())?.let(onUrl) }
            .create()
        input.setOnEditorActionListener { _, _, _ -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick() }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        input.requestFocus()
    }

    fun LinearLayout.addGap(view: View, top: Int = 0, weight: Float = 0f, start: Int = 0) {
        val wide = orientation == LinearLayout.VERTICAL
        val lp = LinearLayout.LayoutParams(
            if (weight > 0) 0 else if (wide) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT, weight,
        )
        lp.topMargin = context.dp(top)
        lp.marginStart = context.dp(start)
        addView(view, lp)
    }
}
