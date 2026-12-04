# Allarme: an Alarmy-style alarm with Device Owner lock-down

Kotlin + Jetpack Compose · Min SDK 26 · Target SDK 35 · package `com.allarme.app`

## Protection for normal users (no computer needed)

Android has no pop-up that can make an app Device Owner. So on first launch, Allarme opens an **Alarm protection** screen. There, a normal user grants everything through Android's own prompts and Settings pages:

| Permission | How it's asked | What it does |
|---|---|---|
| Notifications | System prompt | Shows the alarm and keeps the service alive |
| Alarms & reminders | Settings page | Rings at the exact minute |
| Full-screen alarm (Android 14+) | Settings page | Shows the alarm over the lock screen |
| Display over other apps | Settings page | Lets the ringing screen come back if you switch away |
| Unrestricted battery | System prompt | Battery savers can't kill the alarm |
| **Block escape while ringing** (Accessibility, `admin/AntiEscapeService.kt`) | Disclosure dialog → Accessibility settings | While an alarm rings, closes the power menu, notification shade and other apps, then brings the alarm back. Calls and the keyboard are left alone. It never reads screen content. |
| **Prevent uninstall** (Device admin) | System "Activate device admin app?" prompt | The app can't be uninstalled until this is turned off |
| Camera (optional) | System prompt | Barcode mission |

Device Owner (step 7 below) is still available under "Maximum protection" for people with a computer. It is the only way to block the power menu at system level.

**Before you publish on Google Play:**
- Fill in the **Accessibility API declaration** in Play Console. The in-app disclosure dialog shown before the Accessibility settings open is the "prominent disclosure" that Google requires.
- Declare **USE_EXACT_ALARM** and **USE_FULL_SCREEN_INTENT** as an alarm-clock app. Both are allowed for alarm apps.
- Fill in the **foreground service (mediaPlayback)** declaration with a short video of the alarm ringing.
- Remove the debug-only `testOnly` manifest. Release builds already don't include it. Sign with your own upload key instead of the debug key.
- Users who **sideload** the APK on Android 13+ must allow restricted settings before they can turn on Accessibility: App info → ⋮ → *Allow restricted settings*. Play Store installs don't need this.

## Where each part of the spec lives

| Step | Files |
|---|---|
| 1. Gradle, manifest | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `res/xml/device_admin.xml`, `app/src/debug/AndroidManifest.xml` (testOnly for the ADB escape hatch) |
| 2. Room | `data/AlarmEntity.kt` (+ `MissionType`), `data/AlarmDao.kt`, `data/AlarmDatabase.kt`, `data/AlarmRepository.kt` |
| 3. Scheduler, receivers | `alarm/AlarmScheduler.kt`, `alarm/AlarmReceiver.kt`, `alarm/WakeUpCheckReceiver.kt`, `alarm/BootReceiver.kt`, `alarm/AlarmController.kt` (session state machine), `alarm/Notifications.kt`, `admin/MyDeviceAdminReceiver.kt`, `admin/KioskManager.kt` |
| 4. Ringing service | `service/AlarmForegroundService.kt` |
| 5. Missions | `mission/MathMission.kt`, `mission/BarcodeMission.kt`, `mission/ShakeMission.kt` |
| 6. Screens | `MainActivity.kt`, `ui/HomeScreen.kt`, `ui/EditAlarmScreen.kt`, `ringing/AlarmRingingActivity.kt`, `ringing/WakeUpCheckActivity.kt` |

## Changes from the original spec, and why

- **The database is in device-protected storage, and the receivers, service and ringing screens are `directBootAware`.** A forced reboot resumes the alarm before you enter your PIN. If the database were in normal storage, the alarm would wait until you unlocked the phone.
- **Boot resume uses a 2-second `setAlarmClock` relay.** On Android 15, a `BOOT_COMPLETED` receiver cannot start a `mediaPlayback` foreground service directly. An alarm-clock broadcast can.
- **The sound falls back in a fixed order:** your song, then the default alarm sound, then the default ringtone, then a ToneGenerator beep. Before first unlock the phone may not be able to read your song, and the alarm must still make noise.
- **The "I'm Awake" countdown has a backup alarm at its deadline.** Killing the check screen or rebooting during it cannot skip the re-ring.
- **Safe Mode is blocked while the alarm rings** (`DISALLOW_SAFE_BOOT`). Safe Mode would disable the app. The block is lifted as soon as the mission is done.
- **Fallback to math:** a barcode alarm uses the math mission if no barcode is registered, the camera permission is missing, or the phone is still locked after a reboot. A shake alarm uses math if the phone has no accelerometer. The permission dialog cannot appear inside Lock Task Mode, so the camera permission must be granted ahead of time.
- **A missed alarm still rings.** If the phone was off at alarm time (up to 2 hours ago), the alarm rings as soon as it boots.
- **Deleting an alarm is refused while it is ringing, snoozed or waiting for its wake-up check.**
- **The 7-tap version reset asks for confirmation** before it calls `clearDeviceOwnerApp`.

---

## Step 7: deploy to your phone over USB/ADB (PowerShell)

`adb` is at `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`. Add it to PATH for this shell:

```powershell
$env:Path += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
```

### 7.1 Authorize USB debugging
Your phone currently shows as `unauthorized`. Unlock it, accept the **"Allow USB debugging?"** prompt, and tick "Always allow". Then check:

```powershell
adb devices
```
The phone must be listed as `device`, not `unauthorized`.

### 7.2 Build and install

```powershell
.\gradlew.bat assembleDebug
```
```powershell
adb install -r -t app\build\outputs\apk\debug\app-debug.apk
```
The `-t` flag is required because debug builds are marked `testOnly`. That marking is what makes the ADB emergency removal in 7.8 work.

Open the app once. Then test it without Device Owner: create an alarm and tap **Save & test ring in 10 s**.

### 7.3 Remove all accounts (required by `set-device-owner`)
Go to **Settings → Passwords & accounts** (or **Accounts**) and remove **every** account: Google, Samsung, Xiaomi, WhatsApp backup and so on. Your data stays in the cloud, and you add the accounts back in 7.5. Then confirm that no accounts and no extra users are left:

```powershell
adb shell dumpsys account | Select-String "Account {"
```
```powershell
adb shell pm list users
```
The first command must print nothing. The second must list only `UserInfo{0:...}`. Remove any work profile or secure folder first.

*Xiaomi/MIUI:* also turn on **Developer options → USB debugging (Security settings)**.

### 7.4 Make Allarme the Device Owner

```powershell
adb shell dpm set-device-owner com.allarme.app/.admin.MyDeviceAdminReceiver
```
Expected output: `Success: Device owner set to package ComponentInfo{com.allarme.app/...}`. Check it:

```powershell
adb shell dumpsys device_policy | Select-String "Device Owner" -Context 0,3
```
The status card on the home screen should now say **"Device Owner active: Lock Task armed"**.

### 7.5 Add your accounts back
Go to Settings → Accounts → Add account. Device Owner stays set.

### 7.6 Grant permissions in advance
The ringing screen cannot show permission dialogs while it is pinned, so grant everything now:

```powershell
adb shell pm grant com.allarme.app android.permission.POST_NOTIFICATIONS
```
```powershell
adb shell pm grant com.allarme.app android.permission.CAMERA
```
```powershell
adb shell appops set com.allarme.app SCHEDULE_EXACT_ALARM allow
```
```powershell
adb shell appops set com.allarme.app USE_FULL_SCREEN_INTENT allow
```
```powershell
adb shell dumpsys deviceidle whitelist +com.allarme.app
```
On Samsung, Xiaomi and similar phones, also set **Battery → Unrestricted** for Allarme.

### 7.7 Test the lock-down
1. Create a Math alarm. Tap **Save & test ring in 10 s**, then lock the screen.
2. When it rings, check each of these:
   - The status bar, home and recents are blocked.
   - A long press on power shows no menu.
   - The volume keys do nothing.
3. Force a reboot while it rings by holding power (with volume up on some phones) for about 10–15 seconds. The alarm should ring again about 2 seconds after boot, even before you unlock.
4. Solve the mission. Lock Task ends and the wake-up check is scheduled. For a quick test, set the "Check after" slider to 1 minute.
5. When the check screen appears, let the 60 seconds run out. The alarm should ring again with a new mission.

### 7.8 Emergency exits

**From the phone (developer reset):** on the home screen, tap **Version 1.0.0** 7 times and confirm. This calls `clearDeviceOwnerApp()`.

**From the computer, if you are stuck ringing:**

1. Leave Lock Task Mode immediately:
   ```powershell
   adb shell am task lock stop
   ```
2. Kill the app. This also cancels its pending alarms until you open it again:
   ```powershell
   adb shell am force-stop com.allarme.app
   ```
3. Remove Device Owner. This only works on the debug build, because it is `testOnly`:
   ```powershell
   adb shell dpm remove-active-admin com.allarme.app/.admin.MyDeviceAdminReceiver
   ```
4. Uninstall the app:
   ```powershell
   adb uninstall com.allarme.app
   ```

> ⚠️ A **release** build is not `testOnly`. Once a release build is Device Owner, the only ways back are the 7-tap reset in the app or a factory reset. Stay on the debug build while you are still tuning the app.

## Known limits
- A hardware force-reboot cannot be blocked. The watchdog makes it pointless instead: the alarm comes back within seconds of boot.
- If Do Not Disturb is set to **Total silence**, Android may refuse to raise the alarm volume. The volume loop retries every second. Use the "Alarms only" or priority mode instead.
- An alarm that fires while another alarm is already ringing is skipped. Its next repeat is still scheduled.
