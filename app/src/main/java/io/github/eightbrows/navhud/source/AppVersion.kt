package io.github.eightbrows.navhud.source

import android.content.Context

object AppVersion {
    /** このアプリの版の名前（appVersionName。「20261213-D01」など）。読めなければ空 */
    fun name(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}
