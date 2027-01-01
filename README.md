# BRAVIA Remote 3.21

An independent Android phone remote for compatible Google TVs, with optional Sony controls and a background TV receiver. This project is not affiliated with Sony or Google.

The remote supports compatible Google TV / Android TV devices using their pairing protocol. Sony-specific controls and BRAVIA Link features depend on the TV and receiver. Other manufacturers may use different protocols, so compatibility with every TV is not guaranteed. Android screen sharing asks for consent for each session. Remote access requires a supported reachable route, and a TV whose network is completely off cannot receive an internet wake command.

The phone's private key is stored in Android Keystore. BRAVIA Link accepts commands only from approved paired identities. Keep the repository private if it contains personal configuration and never commit signing keys, certificates, relay secrets or device-specific credentials. The APK build in this repository uses the local Android debug signing key; distributors should configure their own protected release key.

| Folder | Purpose |
| --- | --- |
| phone | Android remote, device pairing, touch, gyro and activity |
| receiver | Optional TV service for extra controls and data |
| relay | Optional privately hosted TLS relay for a single household |
| helper | Optional home computer relay and Wake-on-LAN |

See [Control from anywhere](REMOTE.md) for mobile data, private networking, wake and pause instructions. No helper is required at home. Wallpapers require the compatible TV home launcher, which is distributed separately.

## On your Android phone

1. Install **BRAVIA-Remote-3.21.apk** over your existing BRAVIA Remote. Keeping the old installation preserves a saved Google TV pairing.
2. Turn on your TV and join the same home Wi-Fi. Open BRAVIA Remote and choose your TV. If already paired, the remote opens automatically.
3. If prompted, enter the six characters Google TV shows. For the extra controls, match the short label shown on both devices and choose **Allow** on the TV with its physical remote. There is no second code to type.
4. Open the app again on home Wi-Fi or mobile data. A saved TV reconnects automatically when reachable. Use **Settings → Control from anywhere → Test mobile data** to try the remote on your carrier before leaving home.

If the TV does not appear, use **Enter address**. Check the TV’s current address in Network settings. Avoid guest Wi-Fi or isolated networks. A TV in deep standby might need its physical power button.

To keep a compatible TV reachable with its screen off, open **Settings → Control from anywhere → Enable remote wake** while the TV is on. This optional feature uses more electricity in standby. See [Wake from anywhere](REMOTE.md#wake-from-anywhere) for limitations and a test you can run before leaving home.

Hold **Power** or open **More → Power options** for standby and one-cycle **Deep turnoff**. Deep turnoff lets Android suspend the TV and its network. When the network is offline, use a nearby control to wake the TV. On supported phones, point the top of the phone at the TV and tap **IR** beside the Power button once. The same button switches an awake TV off.

Tap the TV name to rename the room, reconnect, request a new Google TV code or forget the TV. Forgetting deletes this phone's pairing key. When BRAVIA Link is online it also disconnects the phone at the receiver. Google TV manages its own list of paired devices.

## Permissions and setup

Open **Settings → Permissions** in BRAVIA Remote. Phone controls work even while the TV is offline. TV controls show the paired receiver’s current state and open Android settings on the TV. Tap an allowed item to review or change it. Android groups some permissions under the app details page.

On a regular APK install Android grants basic networking and device capabilities. The first phone launch explains optional notifications. The first phone approval on a new receiver offers missing photo, audio and notification permissions once. Reconnecting, updating and switching to Gyro do not open permission screens. If an optional feature is unavailable, choose **Settings → Permissions**. **Set up TV access** requests missing ordinary permissions together, then helps locate **BRAVIA Link Cursor & Lock**. Updates preserve pairing. Android requires approval for each new screen sharing session.

**TV developer options** opens a notice on the TV. From there use **Open options** or **About TV**. If options are hidden, select the Android TV OS build seven times. Developer options are optional for normal use. Enabling them alone cannot grant permissions. Only authorize debugging from a trusted computer.

### Optional Windows installer

The 3.21 Windows bundle contains both signed APKs and **Install-Bravia.ps1**. Extract the bundle and run the script in PowerShell with Android platform-tools available and exactly one authorized TV and one phone connected. Use **-CheckOnly** to verify the APKs and device types without installing anything. The installer verifies the two release hashes before presenting **Install** and **Cancel**. The hashes apply to the packaged release only.

**Install** requests Android runtime grants for phone notifications, TV photos, audio capture and TV notifications. It also requests BRAVIA Link’s screen wake operation on Android 14 or later. This can re-enable permissions you turned off. For updates that preserve revocations, use the ordinary APK installer. The computer is not needed for daily use.

Optional boxes allow TV app usage, notification access for playback, receiver update requests and cursor preparation. Cursor preparation allows an overlay. On an unmanaged primary TV profile, it also allows restricted settings for BRAVIA Link if Android 13 or later has denied them. Select this only if you trust the receiver. If the cursor is off, Android opens Accessibility for you to choose **BRAVIA Link Cursor & Lock**. The service can read screen content and typed text and perform gestures. The installer leaves other accessibility services alone. It never confirms Accessibility or screen sharing for you.

## Find your controls

- **Remote** has a D-pad, volume and channel rockers, playback, Back, Home, Mute and Input. Tap the volume number for a slider. Use Type with a TV text field selected. Numbers closes after five seconds. Assistant opens the TV assistant. More includes HDMI inputs, Guide, playback, sleep and wake.
- **Touchpad** uses swipes until pointer access is enabled. With access, slide to move, tap to click or hold for options. Gyro uses the center button for click and hold. Set the sensitivity under Appearance & controls.
- **Apps** lists launchable TV apps. Tap to launch or use the three dots for favorites, TV app info and locks. Edit changes the order. Without the receiver, this page has streaming shortcuts.
- **Activity** shows today and the past seven days of foreground app use, excluding the home launcher and system UI. Daily limits use this same measure. The TV runs the sleep timer while connected to Link when you set it. The fallback phone timer needs Wi-Fi and can be delayed.
- **Settings** includes appearance, vibration, alerts, wallpapers, live preview, TV permissions and family controls. The family PIN is separate from pairing. Enter the current PIN on the phone to change it. Unlocking an app on TV lasts 30 minutes. The guide uses available playback metadata and personal notes. Google Search opens in a browser when you tap the lookup button.
- **Wallpapers** edits a phone photo at 1920 × 1080 with fill, fit, glass blur, rotation, zoom and repositioning. Import from TV and USB folders, choose a fixed photo, adjust dimming or remove a saved copy. Version 3.21 stops automatic photo rotation and shuffle.
- **Live preview** asks for each session. Read the Android prompt on the TV and use the arrows to select the desired option. The phone's Allow button sends a single OK through the paired Google TV remote for the current pending request. It confirms whichever option the TV has selected. If the TV blocks remote input, use its own remote.
- **Notifications** are optional. Android schedules background checks about every 15 minutes and may delay them. The app checks more often while open.

## TV permissions

BRAVIA Link runs in the background with no launcher entry. It handles the connection, device readings and actions that require TV access. The old dashboard and web control panel are gone. Use **Settings → Permissions** in the phone app to open the corresponding Android screen on the TV. If Sony opens general settings, select the access listed below manually.

| Feature | What to enable on the TV |
| --- | --- |
| Free-moving pointer and app locks | Accessibility → BRAVIA Link Cursor & Lock |
| Visible pointer | Display over other apps for BRAVIA Link |
| Activity and daily limits | Usage access for BRAVIA Link |
| Titles and playback status | Notification access for BRAVIA Link playback |
| Import from TV or USB | Photos and videos for BRAVIA Link |

Only approve features you want. Keep the existing TV home accessibility service enabled. Android may ask for other permissions separately. App locks and sleep actions can display notices on TV. Live preview always requires Android approval for each session. Close it to stop. Protected streams can appear black, and some players hide title information. True Picture Off requires a compatible Sony IP Control configuration and a Sony pre-shared key. Use Dim TV if it is unavailable. HDMI audio and assistant support depend on the connected equipment.

## Package details

The phone APK is the only APK for the phone. **BRAVIA-Link-TV-3.21.apk** updates the existing **com.tvcontrol.hub** installation on the TV, preserving its data. It has no launcher icon. It starts on update and boot when the package is enabled. For a fresh installation, start the receiver by restarting the TV after installation or use the explicit start broadcast from an authorized Android debugging session.

Both Gradle projects use the local Android debug certificate for development releases. Use your own signing setup before distribution. These are private, non-debuggable release builds. The projects use Android SDK 34, Java 17 and Gradle 8.9. To rebuild, configure the local SDK using ANDROID_HOME or local.properties, then run gradlew.bat :app:assembleRelease from phone. The build includes the receiver project and bundles its signed release inside the phone APK. The signing key is not in the source archive.

### Motion pointer

Enable pointer access and toggle Gyro. Aim the phone, tap the center button to select or hold it for options. Turn both toggles off for normal D-pad input. Adjust **Settings → Appearance & controls → Pointer speed** for Gyro and Touchpad.

Version 3.21 requests 100 Hz gyroscope sampling while active. The actual rate depends on the phone. Both input modes use a separate authenticated connection so status checks and preview transfers do not queue ahead of movement. Up to twelve commands can travel before the phone needs a reply. The TV combines movement on each display refresh. Cellular delay and signal quality still affect response time.

Run the pointer tests from the phone folder with a JDK.

    javac -d build/motion app/src/main/java/com/tvcontrol/remote/AirMotion.java app/src/main/java/com/tvcontrol/remote/PointerPipe.java tests/AirMotionTest.java tests/PointerPipeTest.java ../receiver/app/src/main/java/com/tvcontrol/hub/CursorMotion.java ../receiver/tests/CursorMotionTest.java
    java -cp build/motion com.tvcontrol.remote.AirMotionTest
    java -cp build/motion com.tvcontrol.remote.PointerPipeTest
    java -cp build/motion com.tvcontrol.hub.CursorMotionTest

### Scenes, wallpaper editing and file transfer

- Open Parental guide, check the exact title and episode, then choose List scenes with Gemini. This is optional and sends the query to Google using a personal Gemini API key entered in a native dialog. The key stays in activity memory. Clear it from the guide after use. API billing depends on the account. AI summaries may be incomplete. No cited scenes does not guarantee a title is suitable.
- In Wallpapers, select a saved image and choose Edit & apply. Rotate, crop by dragging, zoom, adjust brightness, or fit over a blurred background. Applying creates a new copy. The corner × asks before deleting a saved TV image.
- In More or Settings choose Send file to TV. File selection starts transfer to the paired receiver. Keep the phone app open. Android 10 or newer is required on the TV. Downloads/BRAVIA receives the file via MediaStore. Transfers use a separate pinned connection, reserve 128 MiB of space and publish only after receiving a complete stream. No file is launched or installed.
- See the phone installer instructions below for first use.

### Install and update BRAVIA Link from the phone

1. Use the same trusted home Wi-Fi for both devices. Open **Settings → Install or update receiver** in BRAVIA Remote. Before pairing, choose **Install TV receiver** on the discovery screen.
2. For a new TV or Link 3.8 and earlier, create a five-minute link. Use **Open on TV** after Google TV pairing or enter the displayed address in the TV browser. This temporary HTTP service shares the bundled APK only. Keep the app open. Close the sheet to end sharing.
3. Choose **Download receiver**, open the APK and confirm Android’s installer. Review any prompt about installing from the browser. An existing installation must use the same signing key. Keep the existing installation in place to preserve trust. Use **Start installed receiver** on the landing page if required. First-time TVs still require pairing.
4. For Link 3.9 or later, choose **Update receiver** or **Reinstall receiver**. The saved encrypted connection carries the APK. The receiver checks its package, signer and version and rejects downgrades. If Android requests installation access for BRAVIA Link, review it on the TV and retry. Confirm the installer and wait for the connected version on your phone. No USB or debugging connection is needed for this flow.

The TV must have Android package installation available. A first install also needs a TV browser capable of downloading APK files.
