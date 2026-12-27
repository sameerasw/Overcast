package com.sameerasw.overcast.weather.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.lifecycle.lifecycleScope
import com.sameerasw.overcast.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Waiting screen for [ChatGptLogin]. Without EXTRA_START it only shows an authorization that is already running. */
class ChatGptLoginActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_START = "start"
        private const val EXTRA_CLIENT = "account_client"

        fun intent(context: Context, client: String?): Intent =
            Intent(context, ChatGptLoginActivity::class.java).putExtra(EXTRA_START, true).putExtra(EXTRA_CLIENT, client)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(32, 32, 32, 32)
                addView(TextView(context).apply { setText(R.string.ai_chatgpt_browser_wait) })
                addView(
                    Button(context).apply {
                        setText(android.R.string.cancel)
                        setOnClickListener { ChatGptLogin.cancel() }
                    },
                )
            },
        )
        onBackPressedDispatcher.addCallback(this) { ChatGptLogin.cancel() }
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_START, false)) {
            ChatGptLogin.start(this, intent.getStringExtra(EXTRA_CLIENT))
        }
        lifecycleScope.launch {
            val result = ChatGptLogin.state.first { it != ChatGptLogin.State.RUNNING }
            setResult(if (result == ChatGptLogin.State.SUCCEEDED) RESULT_OK else RESULT_CANCELED)
            finish()
        }
    }
}
