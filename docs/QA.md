# Linq manual QA checklist

One end-to-end pass over every feature, in milestone order. It merges the manual checks from `PROGRESS.md`
(M0 to M12) with duplicates removed and outdated steps (placeholders, "coming soon" buttons) dropped.
Tick each box; write down anything that differs from the expected result.

## Setup

- **Desktop, debug run:** `.\gradlew.bat :desktopApp:run`. This is the only mode with the debug menu
  (three dots: Add sample items, Clear all, Shift clock +1 day).
- **Desktop, release build:** see section M12. "Start with Windows" only works there.
- **Android:** run `androidApp` from Android Studio on an emulator (Android 13 or newer, so the notification
  permission dialog appears). The emulator reaches the PC at `10.0.2.2`. Debug builds have the debug menu,
  the release APK (M12) does not.
- **Real phone checks** are marked *(real phone)*; the emulator cannot see mDNS or use the PC's Wi-Fi.
- Desktop data lives in `%APPDATA%\Linq` (`linq.db`, `files\`, `settings.preferences_pb`, `logs\`).
  Emulator data: Device Explorer `data/data/com.vishruth.linq/`.
- **Firewall:** the first time the desktop app listens, Windows asks whether to allow it (for a Gradle run:
  "OpenJDK Platform binary"; for the installed app: "Linq"). Allow **Private networks**. The emulator does not
  need the rule (its traffic arrives on the host), a real phone does.

## M0 Foundation
- [ ] Light and dark mode: switch the Windows and Android system theme and relaunch; both apps follow it.
  Android 12+ uses the wallpaper colours (dynamic colour).

## M2 Feed UI
Desktop:
- [ ] The window is titled "Linq", has the blue "L" icon in the title bar and taskbar, opens at about 520x760 and
  cannot be made smaller than about 420x600. At the minimum size the top bar (title, chip, icons) and the input bar
  stay visible. Wider than 720 dp, the content stays centred.
- [ ] Debug menu > Add sample items: five cards (text, link, long text, image, "Quarterly report.pdf"). Phone and
  Laptop badges alternate, times read "just now", "1 min ago" and so on.
- [ ] Filter chips: Phone shows 3, Laptop 2, All 5.
- [ ] The long text shows 6 lines and "Show more" / "Show less". The link card has Open (default browser) and Copy.
  Copy shows "Copied" and Ctrl+V in Notepad pastes it.
- [ ] Input bar: Enter sends, Shift+Enter adds a new line, blank input does nothing, a pasted `https://example.com`
  becomes a link card.
- [ ] Delete a card: "Deleted" with Undo; Undo restores it in place. After 5 s it can no longer be undone.
- [ ] Restart: items persist. History and Settings open; the back arrow and Esc return to Today.
- [ ] Debug menu > Clear all: the empty state "Nothing yet. Type below or share something from your phone." shows.

Android emulator:
- [ ] The same feed checks as above (on Android Enter adds a new line; the send button sends).
- [ ] Edge to edge: the top bar sits below the status bar, the input bar above the navigation bar and above the
  keyboard when typing. The field grows to 4 lines, then scrolls.
- [ ] Rotate with text typed, a filter selected and the list scrolled: all of it survives.
- [ ] System back on History or Settings returns to Today; back on Today leaves the app.
- [ ] Kill the app from Recents and reopen: items persist. Open on a link card opens Chrome.

## M3 Desktop server and pairing backend
- [ ] Desktop Settings shows "Pair a phone", "Start pairing", "Server running on port 48721" and
  "No phones paired yet."
- [ ] Start pairing: a 6-digit PIN as "123 456", "Expires in 2:00" counting down, the Wi-Fi address as
  `192.168.x.y:48721` and "Android emulator on this computer: use 10.0.2.2". "Copy PIN and address" shows "Copied".
  Cancel hides the PIN. Waiting 2 minutes shows "The PIN expired. Start pairing again."
- [ ] With a PIN shown, `.\scripts\dev-pair.ps1 -Pin <PIN without the space>` prints health, "Paired with ..." and
  `/me`. Settings shows "Paired with Dev script" and lists the device with "Last seen just now".
- [ ] Unpair that device and confirm: it disappears; the script with the old PIN fails with `pin_expired`.
- [ ] Five wrong PINs with the script: the 6th attempt answers `locked_out` with `retryAfterSeconds`.
- [ ] In the emulator's Chrome, `http://10.0.2.2:48721/api/v1/health` shows
  `{"app":"linq","version":"1.0.0","deviceName":"<PC name>","serverId":"..."}`.

## M4 Android pairing and connection
- [ ] Emulator: "Connect to your laptop" shows. "Use emulator address" fills `10.0.2.2` and `48721`.
  "Test connection" shows "Found Linq on <PC name>". Enter the PIN (numeric keyboard, shown as `123 456`), Pair:
  Today opens with "Paired with <PC name>" and the chip "Connected". The desktop shows "Paired with <emulator>".
- [ ] Swipe the app away and reopen: Today shows directly; the chip goes from "Connecting" to "Connected".
- [ ] Quit the desktop app (tray > Quit): within about 15 s the emulator shows "Offline" and, above the feed, a red
  banner "The laptop does not answer at the saved address and was not found on this network" with
  "Find my laptop again". Start the desktop app: Connected again within about 5 s and the banner disappears.
- [ ] Desktop Settings > Unpair the emulator: within about 15 s the emulator shows the pairing screen with
  "This phone was unpaired from the laptop" (OK dismisses it); address and port are still filled in.
- [ ] Pair again. Emulator Settings shows "Paired laptop" with name, `10.0.2.2:48721` and the chip. "Unpair this
  phone" and confirm: back to pairing, and the desktop list no longer shows it.
- [ ] Five wrong PINs: each shows "Wrong PIN...". The 6th shows "Too many wrong PINs. Try again in 60 s." counting
  down, with Pair disabled.
- [ ] Rotate on the pairing screen with values typed and the keyboard open: values stay, the form scrolls.
- [ ] Errors: `10.0.2.3` + Test connection gives "Cannot reach the laptop..." or "did not answer in time";
  `https://10.0.2.2` gives "Use the plain address, without https://"; a PIN older than 2 minutes gives
  "The PIN has expired. Tap Start pairing again on the laptop."
- [ ] Emulator Settings > Device name: Save shows "Name saved"; blank or over 40 characters shows an error and
  disables Save.

## M5 Text and link sync
- [ ] Desktop chip says "Waiting for phone" until the emulator connects, then "Connected"; desktop Settings lists the
  emulator as "Online now".
- [ ] A note sent on the emulator appears on the desktop within about 1 s with a Phone badge; the clock icon on the
  emulator card disappears. A note typed on the desktop appears on the emulator with a Laptop badge.
- [ ] `https://example.com` sent from either side is a link card with Open on the other side.
- [ ] A card deleted on one side (after the 5 s undo window) disappears on the other.
- [ ] Offline queue: quit the desktop app, type 3 notes on the emulator (chip "Queued", clock icons). Start the
  desktop app: all 3 arrive in order (within at most 30 s; switching to the app retries at once).
- [ ] Airplane mode on the emulator, 2 notes on the desktop, airplane mode off: they arrive.
- [ ] Restart both apps: no duplicates, deleted items stay deleted.
- [ ] Rename the phone in its Settings, then reconnect (restart the desktop app): desktop Settings shows the new name.
- [ ] Debug sample items added on the desktop stay on the desktop only.

## M6 Android share menu and background service
- [ ] After pairing, "Get notified" appears: Allow, then Allow in the system dialog. The shade shows a silent
  "Linq / Connected to <PC>" notification that stays after swiping Linq away from Recents.
- [ ] Share text from Chrome (or `adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "hello from adb" -n com.vishruth.linq/.share.ShareReceiverActivity`):
  toast "Sent to Linq", no Linq screen, text on the desktop within about 1 s. Repeat with Linq swiped away and
  after `adb shell am force-stop com.vishruth.linq`.
- [ ] Share a URL: the desktop shows a link card.
- [ ] Desktop app quit: sharing shows "Saved, will send when your laptop is reachable" and the shade
  "Offline, 1 item waiting". Start the desktop app: it arrives and the notification returns to "Connected to".
- [ ] Emulator in the background, a note from the desktop: notification "From <PC>" with Copy (and Open for links).
  Copy shows "Copied" and removes the notification. Tapping the body opens Today.
- [ ] Six quick notes from the desktop: one summary "N new items from your laptop" or at most 5 grouped notifications.
- [ ] Lock screen (with a screen lock set) shows "New item from your laptop", not the text.
- [ ] Notifications off in system settings: sync still works; Linq Settings shows "Notifications are off" with
  "Turn on".
- [ ] "Unpair this phone": the notification disappears and the service stops
  (`adb shell dumpsys activity services com.vishruth.linq` shows no SyncService).
- [ ] Pair again and reboot the emulator: without opening Linq, "Connected to <PC>" returns within a minute.
  With "Start when phone boots" off: nothing until Linq is opened.
- [ ] "Battery optimization" opens the system app list.
- [ ] Sharing before pairing shows "Pair with your laptop first".

## M7 Desktop clipboard and tray
- [ ] The blue "L" tray icon is present (maybe under the hidden-icons arrow); hover shows "Linq - Phone connected".
- [ ] Ctrl+C in Notepad: a Laptop card within about 1 s, and the text on the emulator. Copying the same text again
  adds nothing. A copied URL is a link card.
- [ ] Copy on a Linq card: "Copied", no new card (no loop).
- [ ] A note from the emulator is pasteable with Ctrl+V right away. With "Copy items from my phone to my clipboard
  automatically" off, it appears in the feed but the clipboard keeps the previous text.
- [ ] Quit Linq, queue 3 notes on the emulator, copy something in Notepad, wait over 2 minutes, start Linq: the notes
  arrive in order and Ctrl+V still pastes the Notepad text (only items younger than 2 minutes are auto-copied).
- [ ] Closing the window with X keeps Linq in the tray (emulator still Connected). Tray > Open Linq (or a
  double-click) brings it back.
- [ ] Tray > Pause capture: tooltip "Linq - Capture is paused", Settings shows "Capture is paused" with Resume.
  Text copied while paused is not sent, also not after Resume; new copies after Resume are.
- [ ] A second start while Linq runs ends within a few seconds and brings the existing window to the front; still
  one tray icon.
- [ ] Tray > Quit: the Linq process disappears from Task Manager within a few seconds; the emulator shows Offline.
- [ ] A password copied from your password manager does NOT appear in Linq (note which manager you used).
- [ ] Files copied in Explorer (without pressing Ctrl+V in Linq) add nothing.
- [ ] `--minimized` (`.\gradlew.bat :desktopApp:run --args="--minimized"`) shows only the tray icon.

## M8 Images and screenshots
- [ ] Win+Shift+S: an image card "Screenshot <date> <time>.png" on the desktop, and on the emulator with a thumbnail
  and a "1920x1080, 2.3 MB"-style line.
- [ ] Share a photo (and then 3 at once) from the emulator: "Sent to Linq", the images arrive; Ctrl+V in Paint
  pastes the latest one.
- [ ] Desktop "Copy image": "Image copied", Ctrl+V in Paint pastes it, no new card.
- [ ] Emulator "Copy image" pastes into an app that accepts images. "Save" gives "Saved to Pictures/Linq" and the
  file shows there with the same name. On API 24 to 28, denying storage access gives
  "Storage permission is needed to save".
- [ ] Desktop "Save": the Windows dialog opens in Downloads in front of Linq with the name filled in; an existing name
  asks to replace. `Get-FileHash` of the copy matches the original.
- [ ] Emulator in the background, a desktop screenshot: notification "Image from <PC>" with "Copy image".
- [ ] Offline both ways: 2 photos shared while the desktop app is quit arrive after it starts; 2 screenshots taken
  while the emulator is in airplane mode download afterwards (progress bar, then the image).
- [ ] Copying an Excel cell (text and image) gives only a text card.
- [ ] Deleting an image card (after 5 s) removes `files\<id>\` on both sides.
- [ ] A 30 MB+ image: the desktop shows "Image too large to send: N MB, limit 25 MB"; sharing one on the emulator is
  refused with a "too large, max 25 MB" toast.
- [ ] Clicking a thumbnail opens the preview; Esc, back or a click closes it.

## M9 Files and PDFs
- [ ] Drag a PDF onto the window: "Drop files to send" overlay, then a card ("Adding..."), then it arrives on the
  emulator with a progress bar. Emulator Open opens a PDF viewer (or "No app can open this file" without one).
  Save gives "Saved <name> to Downloads/Linq".
- [ ] A PDF shared from the emulator: desktop Open opens a copy in the default app; Save opens the dialog in front of
  Linq; the saved file's Properties show the "Unblock" checkbox (came from another computer).
- [ ] Paperclip in the input bar: pick 3 files, 3 cards. Ctrl+C on 2 files in Explorer, Ctrl+V in Linq: 2 cards.
  A dropped folder gives "Folders are not supported"; files dropped with it still go.
- [ ] A 25 MB file (`fsutil file createnew 25mb.bin 26214400`) works both ways. 26214401 bytes or more is refused:
  "File too large, max 25 MB: <name>" on both sides. A zero-byte file: "Empty file skipped: ..." /
  "Empty files cannot be sent".
- [ ] A HEIC photo from the emulator arrives as a file card.
- [ ] "test.pdf.exe" and "run.bat" from the emulator: no Open button on the desktop; Save first asks
  "This type of file can run code on your device. Save anyway?"; Cancel saves nothing.
- [ ] Mixed offline queue both ways (note, image, file): everything arrives, the text first.
- [ ] Deleting a 20 MB file during its transfer stops it and leaves no partial file and no card on the other side.
- [ ] Saving into a folder Windows does not allow (for example `C:\Windows`) shows
  "Windows did not allow saving in that folder. Pick another folder."

## M10 Discovery and resilience
- [ ] Fresh pairing screen on the emulator: "Laptops on this network" with "No laptops found. On an emulator or a
  hotspot, enter the address manually."; manual entry still pairs. On Android 17, allow "Nearby devices" first.
- [ ] Port fallback: quit Linq, occupy 48721 (`$l = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Any, 48721); $l.Start()`),
  start Linq: it uses 48722 (Settings shows it). Within about a minute the emulator reconnects to 10.0.2.2:48722 and
  its Settings and notification show the new address. Then `$l.Stop()`.
- [ ] Sleep the laptop for a minute (or suspend the Linq process for over 30 s): the phone reconnects after resume,
  and nothing copied before the sleep is sent again.
- [ ] Airplane mode on the emulator: Offline at once and the banner "This phone has no network connection"; a note
  typed meanwhile is sent after airplane mode is off.
- [ ] *(real phone)* Same Wi-Fi: the pairing screen lists the laptop within about 5 s; tapping it fills address and
  port.
- [ ] *(real phone)* Change the laptop's IP while paired: the phone finds it again without re-pairing and Settings
  shows the new saved address.
- [ ] *(real phone)* "Let my phone find this laptop automatically" off: "Not announced on the network", the laptop
  leaves the phone's list, the paired phone keeps working.
- [ ] *(real phone)* Hotspot: laptop on the phone's hotspot, pair with the address shown in desktop Settings.

## M11 History, rollover, cleanup, autostart, storage
- [ ] Debug build: add note "A", debug menu > "Shift clock +1 day": within about 10 s Today is empty and History
  shows "A" under "Yesterday". Add "B" and shift again: "B" under "Yesterday", "A" under a date such as "Dec 4".
  History cards have the same actions as Today. A restart resets the shift.
- [ ] Cleanup: keep shifting (8 shifts in total): "A" disappears from History, and for a file or image its folder in
  `files\` is gone. The other device keeps its copy.
- [ ] Settings > Storage shows the space used. "Clear all items": Cancel does nothing; Clear empties Today and
  History, shows "All items cleared", the number drops to about the database size; the other device keeps its items.
- [ ] Under `.\gradlew.bat :desktopApp:run`, "Start with Windows" is disabled with "Available in the installed app".
  The installed-app part is in M12.

## M12 Hardening, accessibility and release builds
Release builds:
- [ ] `.\gradlew.bat :desktopApp:packageReleaseExe` writes
  `desktopApp\build\compose\binaries\main-release\exe\Linq-1.0.0.exe`. Run it: it installs per user (no admin
  prompt) into `%LOCALAPPDATA%\Linq`, with Start menu and desktop shortcuts with the "L" icon. If Windows shows
  "An Application Control policy has blocked this file" or SmartScreen, see README "Troubleshooting".
- [ ] Start the installed Linq: Windows Firewall asks about "Linq" (allow Private). The window has no debug menu
  (no three dots). The emulator pairs and syncs as before.
- [ ] Installed app: Settings > "Start with Windows" is enabled. On: `Linq.lnk` appears in `shell:startup`
  (Win+R), target `Linq.exe`, arguments `--minimized`. Sign out and in: Linq starts in the tray only.
  Off: the shortcut is gone.
- [ ] Installing a newer build over it upgrades in place (one entry in Settings > Apps); data in `%APPDATA%\Linq`
  is kept. Uninstall from Settings > Apps removes the program but keeps `%APPDATA%\Linq`.
- [ ] Release APK: `.\gradlew.bat :androidApp:assembleRelease` and
  `adb install -r androidApp\build\outputs\apk\release\androidApp-release.apk` (it installs over the debug build: both
  are signed with the debug key, and the data is kept). The launcher shows the blue "L"
  icon (also as a themed icon on Android 13+ with themed icons on). There is no debug menu.
- [ ] Release APK smoke test of the R8 rules: pair with the desktop, send a text, a link, an image and a PDF in both
  directions, delete one, restart the app (Room), share from another app. Nothing crashes and everything arrives.
  `.\gradlew.bat :androidApp:verifyReleaseKeepRules` passes.

Logs and errors:
- [ ] `%APPDATA%\Linq\logs\linq.log` has one line per event ("Starting Linq 1.0.0", "Server listening on port ...").
  Search it for a note you sent and for a PIN you used: neither appears. After about 1 MB it rolls over to
  `linq.1.log`; at most 5 files exist.
- [ ] Failure messages are readable: not paired (share before pairing), laptop unreachable (Today banner and Settings
  "Last problem"), file too large, storage full (unit tested only), permission denied (Android storage on API 24-28,
  Windows protected folder on save, Android 17 Nearby devices).
- [ ] Retry: a FAILED card on the phone (red mark, "Not sent" or the transfer error) has a Retry button. Retry sets
  it back to waiting (clock icon) and sends it again. A permanent cause (for example a file over 25 MB that the
  laptop refuses) fails again with the same message; a temporary one (the laptop was out of storage) then succeeds,
  which the end-to-end test covers for images and files.

Accessibility:
- [ ] Desktop keyboard only: Tab moves through the top bar, filter chips, cards' buttons and the input bar (Tab leaves
  the multi-line input instead of typing a tab). Enter or Space activates the focused button or switch. Esc leaves
  History and Settings wherever the focus is, and closes dialogs.
- [ ] Android TalkBack: every icon button is announced (History, Settings, More options, Delete, Send, Add files,
  Back, Close). The connection chip is read as "Connection: Connected" and changes are announced. Each Settings switch
  is read with its title and state, and tapping the whole row toggles it.
- [ ] Android: all buttons, chips and switches are at least 48 dp tall to tap (Layout Inspector or
  Accessibility Scanner shows no touch-target warnings).
