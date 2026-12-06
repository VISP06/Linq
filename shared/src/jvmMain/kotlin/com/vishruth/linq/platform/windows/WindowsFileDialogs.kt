package com.vishruth.linq.platform.windows

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.vishruth.linq.data.FileExtensions
import com.vishruth.linq.platform.DialogFilter
import com.vishruth.linq.platform.SaveRequest
import java.io.File
import java.lang.ref.Reference

/**
 * The modern Windows file dialogs (`IFileSaveDialog`, `IFileOpenDialog`, Vista and later) through JNA core.
 * Every dialog runs on its own short-lived thread with a single-threaded COM apartment, as the shell requires;
 * the calling thread waits. [owner] is the window handle the dialog is modal to (it opens in front of it).
 */
internal object WindowsFileDialogs {
    /** Shows the save dialog. Null when the user cancels. Throws [ComException] when the dialog cannot be used. */
    fun save(owner: Pointer?, title: String, request: SaveRequest, folder: File?): File? = onStaThread {
        createInstance(CLSID_FILE_SAVE_DIALOG, IID_FILE_SAVE_DIALOG).use { dialog ->
            val keepAlive = configureSave(dialog, title, request, folder)
            val result = try {
                show(dialog, owner)
            } finally {
                Reference.reachabilityFence(keepAlive)
            }
            result?.use { File(filePath(it)) }
        }
    }

    /** Shows the multi-select open dialog. Empty when the user cancels. Throws [ComException] on failure. */
    fun openFiles(owner: Pointer?, title: String): List<File> = onStaThread {
        createInstance(CLSID_FILE_OPEN_DIALOG, IID_FILE_OPEN_DIALOG).use { dialog ->
            configureOpen(dialog, title)
            val hresult = dialog.call(SLOT_SHOW, owner)
            if (hresult == HRESULT_CANCELLED) return@onStaThread emptyList()
            if (hresult < 0) throw ComException("IFileOpenDialog.Show", hresult)
            val array = PointerByReference()
            dialog.check(SLOT_OPEN_GET_RESULTS, "IFileOpenDialog.GetResults", array)
            ComObject(array.value).use { items ->
                val count = IntByReference()
                items.check(SLOT_ARRAY_GET_COUNT, "IShellItemArray.GetCount", count)
                (0 until count.value).map { index ->
                    val item = PointerByReference()
                    items.check(SLOT_ARRAY_GET_ITEM_AT, "IShellItemArray.GetItemAt", index, item)
                    ComObject(item.value).use { File(filePath(it)) }
                }
            }
        }
    }

    /**
     * Sets title, options, type list, default extension, folder and file name; everything except showing it, so
     * tests can check it without a window. Returns the native strings the dialog still points to (keep them alive
     * until the dialog is closed).
     */
    fun configureSave(dialog: ComObject, title: String, request: SaveRequest, folder: File?): List<Memory> {
        addOptions(dialog, FOS_OVERWRITEPROMPT or FOS_PATHMUSTEXIST or FOS_FORCEFILESYSTEM or FOS_NOCHANGEDIR)
        dialog.check(SLOT_SET_TITLE, "IFileDialog.SetTitle", WString(title))
        val keepAlive = setFileTypes(dialog, request.filters)
        FileExtensions.of(request.suggestedName)?.let { dialog.check(SLOT_SET_DEFAULT_EXTENSION, "IFileDialog.SetDefaultExtension", WString(it)) }
        folder?.takeIf { it.isDirectory }?.let { setFolder(dialog, it) }
        dialog.check(SLOT_SET_FILE_NAME, "IFileDialog.SetFileName", WString(request.suggestedName))
        return keepAlive
    }

    fun configureOpen(dialog: ComObject, title: String) {
        addOptions(dialog, FOS_ALLOWMULTISELECT or FOS_FILEMUSTEXIST or FOS_PATHMUSTEXIST or FOS_FORCEFILESYSTEM or FOS_NOCHANGEDIR)
        dialog.check(SLOT_SET_TITLE, "IFileDialog.SetTitle", WString(title))
    }

    /** Creates a COM object of [clsid] with interface [iid]. Call only on a COM thread (see [onStaThread]). */
    fun createInstance(clsid: String, iid: String): ComObject {
        val result = PointerByReference()
        val hresult = ole32("CoCreateInstance").invokeInt(arrayOf(guidMemory(clsid), Pointer.NULL, CLSCTX_INPROC_SERVER, guidMemory(iid), result))
        if (hresult < 0) throw ComException("CoCreateInstance", hresult)
        return ComObject(result.value)
    }

    /** Runs [block] on a new thread with a single-threaded COM apartment and waits for it. */
    fun <T> onStaThread(block: () -> T): T {
        var outcome: Result<T>? = null
        val thread = Thread({
            outcome = runCatching {
                val init = ole32("CoInitializeEx").invokeInt(arrayOf(Pointer.NULL, COINIT_APARTMENTTHREADED or COINIT_DISABLE_OLE1DDE))
                if (init < 0) throw ComException("CoInitializeEx", init)
                try {
                    block()
                } finally {
                    ole32("CoUninitialize").invokeVoid(emptyArray())
                }
            }
        }, "Linq file dialog")
        thread.isDaemon = true
        thread.start()
        thread.join()
        return requireNotNull(outcome) { "the dialog thread ended without a result" }.getOrThrow()
    }

    /** The current option flags (for tests). */
    fun options(dialog: ComObject): Int = IntByReference().also { dialog.check(SLOT_GET_OPTIONS, "IFileDialog.GetOptions", it) }.value

    /** The file name in the name box (for tests). */
    fun fileName(dialog: ComObject): String = takeString(SLOT_GET_FILE_NAME, dialog, "IFileDialog.GetFileName")

    /** The 1-based index of the selected type (for tests). */
    fun fileTypeIndex(dialog: ComObject): Int =
        IntByReference().also { dialog.check(SLOT_GET_FILE_TYPE_INDEX, "IFileDialog.GetFileTypeIndex", it) }.value

    /** The folder the dialog will open in (for tests). */
    fun folder(dialog: ComObject): File {
        val item = PointerByReference()
        dialog.check(SLOT_GET_FOLDER, "IFileDialog.GetFolder", item)
        return ComObject(item.value).use { File(filePath(it)) }
    }

    private fun show(dialog: ComObject, owner: Pointer?): ComObject? {
        val hresult = dialog.call(SLOT_SHOW, owner)
        if (hresult == HRESULT_CANCELLED) return null
        if (hresult < 0) throw ComException("IFileDialog.Show", hresult)
        val item = PointerByReference()
        dialog.check(SLOT_GET_RESULT, "IFileDialog.GetResult", item)
        return ComObject(item.value)
    }

    private fun addOptions(dialog: ComObject, flags: Int) {
        dialog.check(SLOT_SET_OPTIONS, "IFileDialog.SetOptions", options(dialog) or flags)
    }

    /** `COMDLG_FILTERSPEC[]`: pairs of wide-string pointers (label, "*.png;*.x"). Selects the first entry. */
    private fun setFileTypes(dialog: ComObject, filters: List<DialogFilter>): List<Memory> {
        if (filters.isEmpty()) return emptyList()
        val strings = filters.flatMap { listOf(wideString(it.label), wideString(it.spec)) }
        val specs = Memory(strings.size.toLong() * Native.POINTER_SIZE)
        strings.forEachIndexed { index, text -> specs.setPointer(index.toLong() * Native.POINTER_SIZE, text) }
        dialog.check(SLOT_SET_FILE_TYPES, "IFileDialog.SetFileTypes", filters.size, specs)
        dialog.check(SLOT_SET_FILE_TYPE_INDEX, "IFileDialog.SetFileTypeIndex", 1)
        return strings + specs
    }

    private fun setFolder(dialog: ComObject, folder: File) {
        val item = PointerByReference()
        val hresult = shell32("SHCreateItemFromParsingName")
            .invokeInt(arrayOf(WString(folder.absolutePath), Pointer.NULL, guidMemory(IID_SHELL_ITEM), item))
        if (hresult < 0) return
        ComObject(item.value).use { dialog.check(SLOT_SET_FOLDER, "IFileDialog.SetFolder", it.pointer) }
    }

    /** The file system path of an `IShellItem`. */
    private fun filePath(item: ComObject): String = takeString(SLOT_ITEM_GET_DISPLAY_NAME, item, "IShellItem.GetDisplayName", SIGDN_FILESYSPATH)

    /** Calls a method that returns a `CoTaskMemAlloc` wide string, reads it and frees it. */
    private fun takeString(slot: Int, target: ComObject, what: String, vararg before: Any?): String {
        val out = PointerByReference()
        target.check(slot, what, *before, out)
        val text = out.value ?: return ""
        return try {
            text.getWideString(0)
        } finally {
            ole32("CoTaskMemFree").invokeVoid(arrayOf(text))
        }
    }

    private fun wideString(text: String): Memory =
        Memory((text.length + 1L) * Native.WCHAR_SIZE).apply { setWideString(0, text) }

    private fun ole32(name: String): Function = NativeLibrary.getInstance("ole32").getFunction(name, Function.ALT_CONVENTION)

    private fun shell32(name: String): Function = NativeLibrary.getInstance("shell32").getFunction(name, Function.ALT_CONVENTION)

    const val CLSID_FILE_SAVE_DIALOG = "C0B4E2F3-BA21-4773-8DBA-335EC946EB8B"
    const val IID_FILE_SAVE_DIALOG = "84BCCD23-5FDE-4CDB-AEA4-AF64B83D78AB"
    const val CLSID_FILE_OPEN_DIALOG = "DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7"
    const val IID_FILE_OPEN_DIALOG = "D57C7288-D4AD-4768-BE02-9D969532D960"
    private const val IID_SHELL_ITEM = "43826D1E-E718-42EE-BC55-A1E261C37BFE"

    // IModalWindow / IFileDialog vtable slots (IUnknown is 0 to 2), from ShObjIdl_core.h.
    private const val SLOT_SHOW = 3
    private const val SLOT_SET_FILE_TYPES = 4
    private const val SLOT_SET_FILE_TYPE_INDEX = 5
    private const val SLOT_GET_FILE_TYPE_INDEX = 6
    private const val SLOT_SET_OPTIONS = 9
    private const val SLOT_GET_OPTIONS = 10
    private const val SLOT_SET_FOLDER = 12
    private const val SLOT_GET_FOLDER = 13
    private const val SLOT_SET_FILE_NAME = 15
    private const val SLOT_GET_FILE_NAME = 16
    private const val SLOT_SET_TITLE = 17
    private const val SLOT_GET_RESULT = 20
    private const val SLOT_SET_DEFAULT_EXTENSION = 22

    // IFileOpenDialog, IShellItem and IShellItemArray slots.
    private const val SLOT_OPEN_GET_RESULTS = 27
    private const val SLOT_ITEM_GET_DISPLAY_NAME = 5
    private const val SLOT_ARRAY_GET_COUNT = 7
    private const val SLOT_ARRAY_GET_ITEM_AT = 8

    const val FOS_OVERWRITEPROMPT = 0x2
    const val FOS_NOCHANGEDIR = 0x8
    const val FOS_FORCEFILESYSTEM = 0x40
    const val FOS_ALLOWMULTISELECT = 0x200
    const val FOS_PATHMUSTEXIST = 0x800
    const val FOS_FILEMUSTEXIST = 0x1000

    private const val CLSCTX_INPROC_SERVER = 0x1
    private const val COINIT_APARTMENTTHREADED = 0x2
    private const val COINIT_DISABLE_OLE1DDE = 0x4
    private const val SIGDN_FILESYSPATH = 0x80058000.toInt()

    /** `HRESULT_FROM_WIN32(ERROR_CANCELLED)`: the user closed the dialog. */
    private const val HRESULT_CANCELLED = 0x800704C7.toInt()
}
