package com.sameerasw.overcast.supporter

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

object Supporter {
    const val isSupporter = false

    fun initialize(context: Context) = Unit

    fun clear() = Unit
}

@Composable
fun SupporterSection(modifier: Modifier = Modifier) = Unit
