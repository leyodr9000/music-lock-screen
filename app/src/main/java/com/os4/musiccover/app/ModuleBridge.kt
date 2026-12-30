package com.os4.musiccover.app

internal object ModuleBridge {
    fun restartSystemUi(): Boolean = kill("com.android.systemui")

    private fun kill(process: String): Boolean = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "kill \$(pidof $process)"))
        p.waitFor() == 0
    } catch (_: Throwable) {
        false
    }
}
