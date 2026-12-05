package com.vishruth.linq.app

import java.awt.Frame

/** The main window, set by the desktop shell once it exists, so native dialogs can be parented to it. */
class DesktopWindowRef {
    @Volatile
    var frame: Frame? = null
}
