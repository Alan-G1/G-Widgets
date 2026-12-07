package com.marketwidget.rates

import android.app.Activity
import android.os.Bundle
import android.view.Window
import android.widget.LinearLayout
import android.widget.Toast

class SearchChoiceActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setFinishOnTouchOutside(true)
        setTitle(R.string.search_where)
        val options = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SettingsUi.dp(this@SearchChoiceActivity, 20)
            setPadding(pad, pad, pad, pad)
        }
        options.addView(SettingsUi.label(this, getString(R.string.search_where), 22f, true))
        fun choice(label: Int, launch: (Activity) -> Boolean) {
            options.addView(SettingsUi.button(this, label) {
                if (!launch(this)) Toast.makeText(this, R.string.widget_action_unavailable, Toast.LENGTH_SHORT).show()
                finish()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = SettingsUi.dp(this@SearchChoiceActivity, 8) })
        }
        choice(R.string.search_google, SearchActions::search)
        choice(R.string.search_browser, SearchActions::browser)
        setContentView(options)
    }
}
