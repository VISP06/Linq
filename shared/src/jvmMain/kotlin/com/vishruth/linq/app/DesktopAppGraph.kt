package com.vishruth.linq.app

import com.vishruth.linq.platform.DesktopFileImporter

/**
 * The desktop object graph: the shared [container] plus what only the desktop shell uses: the main [window]
 * reference (for parenting native dialogs) and the [importer] for drag and drop and Ctrl+V.
 */
class DesktopAppGraph(val container: AppContainer, val window: DesktopWindowRef, val importer: DesktopFileImporter)
