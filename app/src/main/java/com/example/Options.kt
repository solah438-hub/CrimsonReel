package com.example

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

class Options(context: Context) {
    private val store = context.getSharedPreferences("library_options", Context.MODE_PRIVATE)
    private fun saved(key: String, default: Int): kotlin.properties.ReadWriteProperty<Any?, Int> {
        val state = mutableIntStateOf(store.getInt(key, default))
        return object : kotlin.properties.ReadWriteProperty<Any?, Int> {
            override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.intValue
            override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Int) {
                state.intValue = value
                store.edit().putInt(key, value).apply()
            }
        }
    }
    var folderChosen by saved("folderChosen", 0)
    private var path by mutableStateOf(store.getString("folder", "").orEmpty())
    var folder: String
        get() = path
        set(value) {
            path = value
            store.edit().putString("folder", value).apply()
        }
    var theme by saved("theme", 0)
    var columns by saved("columns", 0)
    var reduced by saved("reduced", 0)
    var quality by saved("quality", 0)
    var wifi by saved("wifi", 0)
    var pauseMinutes by saved("pauseMinutes", 5)
    var tutorial by saved("tutorial", 1)
    var history by saved("history", 0)
}

@Composable
fun reelApp() = LocalContext.current.applicationContext as CrimsonReelApp
