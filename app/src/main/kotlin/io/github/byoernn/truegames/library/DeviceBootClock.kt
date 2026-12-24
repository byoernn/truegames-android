package io.github.byoernn.truegames.library

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import io.github.byoernn.truegames.data.parental.BootClock

class DeviceBootClock(private val context: Context) : BootClock {
    override fun elapsed(): Long = SystemClock.elapsedRealtime()
    override fun bootCount(): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
