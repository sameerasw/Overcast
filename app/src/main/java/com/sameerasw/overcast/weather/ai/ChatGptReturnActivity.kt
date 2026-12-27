package com.sameerasw.overcast.weather.ai

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Browser return trampoline. No authorization result is accepted through this exported activity. */
class ChatGptReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (intent.action == Intent.ACTION_VIEW &&
            uri != null && uri.scheme == "$packageName.oauth" && uri.host == "return" &&
            uri.path.isNullOrEmpty() && uri.query == null && uri.fragment == null &&
            ChatGptLoginActivity.browserReturnPending) {
            startActivity(Intent(this, ChatGptLoginActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            ))
        }
        finish()
    }
}
