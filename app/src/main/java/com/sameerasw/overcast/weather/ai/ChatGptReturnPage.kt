package com.sameerasw.overcast.weather.ai

/** Static callback document: the URL never carries OAuth codes, tokens, state or account identity. */
internal object ChatGptReturnPage {
    fun returnLink(appPackage: String): String {
        require(appPackage.matches(Regex("[a-zA-Z0-9_.]+")))
        return "intent://return#Intent;scheme=$appPackage.oauth;package=$appPackage;end"
    }

    fun html(appPackage: String): String {
        val link = returnLink(appPackage)
        return """<!doctype html><html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Return to Overcast</title><style>
            :root{color-scheme:light dark}body{font-family:system-ui,sans-serif;margin:0;display:grid;min-height:100vh;place-items:center}
            main{max-width:24rem;padding:1.5rem;text-align:center}a{display:block;padding:1rem;background:#397bdb;color:white;border-radius:1.5rem;font-weight:600;text-decoration:none}
            </style></head><body><main><h1>Return to Overcast</h1><p>Overcast will finish connecting your account. If the app does not open automatically, tap below or switch back to it.</p>
            <a href="$link">Open Overcast</a></main><script>setTimeout(function(){location.href="$link"},400)</script></body></html>"""
    }
}
