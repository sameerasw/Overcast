/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: UI Utilities
 * File: SearchEngine.kt
 * Description: Search engines available for web lookups.
 */

package com.sameerasw.overcast.utils

import android.net.Uri

enum class SearchEngine(val id: String, val label: String, private val baseUrl: String) {
    GOOGLE("google", "Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q="),
    QWANT("qwant", "Qwant", "https://www.qwant.com/?q="),
    ECOSIA("ecosia", "Ecosia", "https://www.ecosia.org/search?q="),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/sp/search?query="),
    BING("bing", "Bing", "https://www.bing.com/search?q="),
    ;

    fun urlFor(query: String): String = baseUrl + Uri.encode(query)

    companion object {
        fun fromId(id: String?): SearchEngine = entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}
