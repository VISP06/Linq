package com.vishruth.linq.platform.autostart

import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.warn
import com.vishruth.linq.platform.Autostart
import com.vishruth.linq.ui.Strings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * "Start with Windows" as a shortcut `Linq.lnk` in the current user's Startup folder ([startupDir], normally
 * `%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup`) that runs [executable] with `--minimized`. No admin
 * rights and no registry. [executable] is the installed app's exe; when the app runs from Gradle there is none and
 * the switch is disabled. The shortcut itself is the state: the switch shows whether it exists.
 */
class StartupShortcutAutostart(
    private val startupDir: File?,
    private val executable: File?,
    private val writer: ShortcutWriter,
    private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : Autostart {
    override val unavailableReason: String? = when {
        startupDir == null -> Strings.AUTOSTART_NO_FOLDER
        executable == null || !executable.isFile -> Strings.AUTOSTART_NOT_INSTALLED
        else -> null
    }

    private val shortcut: File? get() = startupDir?.let { File(it, SHORTCUT_NAME) }

    override suspend fun isEnabled(): Boolean = withContext(dispatcher) { shortcut?.isFile == true }

    override suspend fun setEnabled(enabled: Boolean): Boolean = withContext(dispatcher) {
        val link = shortcut ?: return@withContext false
        try {
            if (enabled) {
                val target = executable?.takeIf { unavailableReason == null } ?: return@withContext false
                link.parentFile?.mkdirs()
                writer.write(link, target, ARGUMENTS)
            } else {
                if (link.exists() && !link.delete()) throw IOException("could not delete the shortcut")
            }
            link.isFile == enabled
        } catch (e: IOException) {
            logger.warn(TAG, "Autostart change failed: ${e::class.simpleName}")
            false
        }
    }

    companion object {
        const val SHORTCUT_NAME = "Linq.lnk"
        const val ARGUMENTS = "--minimized"
        private const val TAG = "Autostart"

        /** `%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup`, or null when `APPDATA` is not set. */
        fun defaultStartupDir(appData: String? = System.getenv("APPDATA")): File? =
            appData?.takeIf { it.isNotBlank() }?.let { File(it, "Microsoft\\Windows\\Start Menu\\Programs\\Startup") }

        /** The installed app's exe (set by jpackage as `jpackage.app-path`), or null when run from Gradle or the IDE. */
        fun packagedExecutable(appPath: String? = System.getProperty("jpackage.app-path")): File? =
            appPath?.takeIf { it.isNotBlank() }?.let(::File)
    }
}
