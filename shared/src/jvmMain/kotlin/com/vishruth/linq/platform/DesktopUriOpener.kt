package com.vishruth.linq.platform

import java.awt.Desktop
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

class DesktopUriOpener : UriOpener {
    override fun open(uri: String): Boolean {
        if (!isWebLink(uri) || !Desktop.isDesktopSupported()) return false
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.BROWSE)) return false
        return try {
            desktop.browse(URI(uri))
            true
        } catch (_: IOException) {
            false
        } catch (_: URISyntaxException) {
            false
        }
    }
}
