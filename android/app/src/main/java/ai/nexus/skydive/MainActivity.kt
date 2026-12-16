package ai.nexus.skydive

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 13, 19)
        window.navigationBarColor = Color.rgb(9, 13, 19)
        setContentView(buildDashboard())
    }

    private fun buildDashboard(): ScrollView {
        val scroll = ScrollView(this).apply {
            id = R.id.nexus_dashboard_root
            setBackgroundColor(Color.rgb(9, 13, 19))
            isFillViewport = true
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        column.addView(TextView(this).apply {
            id = R.id.nexus_title
            text = "NEXUS SKYDIVE"
            textSize = 25f
            setTextColor(Color.rgb(236, 242, 250))
            letterSpacing = 0.07f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        column.addView(TextView(this).apply {
            text = "ANDROID LIVE MULTIMODAL ASSISTANT"
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(Color.rgb(129, 154, 181))
            setPadding(0, dp(5), 0, dp(22))
        })

        column.addView(sectionLabel("LOCAL INTELLIGENCE"))
        column.addView(statusCard(
            R.id.nexus_model_status,
            "NO LOCAL MODEL",
            "Import Gemma 3n E2B int4 into private app storage. Approximate model size: 3.66 GB. No paid API or automatic cloud fallback."
        ))

        column.addView(sectionLabel("LIVE SESSION"))
        column.addView(statusCard(
            R.id.nexus_live_status,
            "STANDBY",
            "Camera and microphone are off. Capture will start only after a model is ready and you grant permission."
        ))

        column.addView(actionButton(R.id.nexus_start_live, "LIVE CAMERA + AUDIO — NOT READY").apply {
            isEnabled = false
            alpha = 0.45f
        })
        column.addView(actionButton(R.id.nexus_stop_live, "STOP / TAKE OVER").apply {
            isEnabled = false
            alpha = 0.45f
        })

        column.addView(sectionLabel("LIVE UNDERSTANDING"))
        column.addView(statusCard(
            View.generateViewId(),
            "WAITING FOR LOCAL MODEL",
            "The target pipeline combines timestamped camera frames and bounded microphone audio, then streams model responses on this phone."
        ))

        column.addView(sectionLabel("PRIVACY"))
        column.addView(statusCard(
            View.generateViewId(),
            "ON-DEVICE FIRST",
            "This starter build declares no INTERNET permission. The camera and microphone are not started by this screen."
        ))

        scroll.addView(column)
        return scroll
    }

    private fun sectionLabel(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 10f
        letterSpacing = 0.14f
        setTextColor(Color.rgb(125, 155, 188))
        setPadding(0, dp(20), 0, dp(9))
    }

    private fun statusCard(viewId: Int, title: String, detail: String): TextView = TextView(this).apply {
        id = viewId
        text = title + "\n" + detail
        textSize = 13f
        setTextColor(Color.rgb(218, 229, 241))
        setPadding(dp(16), dp(15), dp(16), dp(15))
        setBackgroundColor(Color.rgb(21, 30, 42))
        gravity = Gravity.CENTER_VERTICAL
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.bottomMargin = dp(10)
        layoutParams = params
    }

    private fun actionButton(viewId: Int, label: String): Button = Button(this).apply {
        id = viewId
        text = label
        textSize = 12f
        isAllCaps = false
        setTextColor(Color.rgb(238, 244, 252))
        setBackgroundColor(Color.rgb(42, 74, 107))
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(54)
        )
        params.bottomMargin = dp(8)
        layoutParams = params
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
