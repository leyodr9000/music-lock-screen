package com.os4.musiccover.app
import com.os4.musiccover.LogLevel
import android.content.Context
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object LsposedService {
    private const val PREFS_NAME = "app_settings"

    private val bound = MutableStateFlow<XposedService?>(null)

    /** The bound service, for a page that has to ask again once it arrives. */
    val service: StateFlow<XposedService?> = bound

    @Volatile private var registered = false

    fun init(context: Context) {
        if (registered) return
        registered = true
        val app = context.applicationContext
        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                // The app's copy is the setting; the group is only where the module reads it. A
                // group that was never written, or was lost with LSPosed's data, gets it again.
                write(service, logLevel(app))
                bound.value = service
            }

            override fun onServiceDied(service: XposedService) {
                if (bound.value === service) bound.value = null
            }
        })
    }

    fun logLevel(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(LogLevel.KEY, LogLevel.NORMAL)

    private fun write(service: XposedService, level: Int) {
        runCatching {
            service.getRemotePreferences(LogLevel.GROUP).edit().putInt(LogLevel.KEY, level).apply()
        }
    }
}
