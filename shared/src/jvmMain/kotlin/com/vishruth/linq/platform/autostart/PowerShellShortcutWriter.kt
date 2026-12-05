package com.vishruth.linq.platform.autostart

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Creates the `.lnk` with the Windows Script Host COM object through a hidden PowerShell. The paths are passed in
 * environment variables, never pasted into the script, so no quoting or injection issue can arise.
 */
class PowerShellShortcutWriter(private val timeoutSeconds: Long = TIMEOUT_SECONDS) : ShortcutWriter {
    override fun write(link: File, target: File, arguments: String) {
        val script = "\$s = (New-Object -ComObject WScript.Shell).CreateShortcut(\$env:LINQ_LINK); " +
            "\$s.TargetPath = \$env:LINQ_TARGET; \$s.Arguments = \$env:LINQ_ARGS; " +
            "\$s.WorkingDirectory = \$env:LINQ_DIR; \$s.Save()"
        val process = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", script)
            .redirectErrorStream(true)
            .apply {
                environment()["LINQ_LINK"] = link.absolutePath
                environment()["LINQ_TARGET"] = target.absolutePath
                environment()["LINQ_ARGS"] = arguments
                environment()["LINQ_DIR"] = target.absoluteFile.parent.orEmpty()
            }
            .start()
        process.inputStream.readBytes()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IOException("PowerShell did not finish")
        }
        if (process.exitValue() != 0 || !link.isFile) throw IOException("PowerShell exit ${process.exitValue()}")
    }

    private companion object {
        const val TIMEOUT_SECONDS = 15L
    }
}
