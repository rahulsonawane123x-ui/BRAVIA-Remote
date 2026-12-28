# BRAVIA Remote 3.5

An independent Android phone remote for compatible Google TVs, with optional Sony controls and a background TV receiver. This project is not affiliated with Sony or Google.

| Folder | Purpose |
| --- | --- |
| phone | Android remote, device pairing, touch, gyro and activity |
| receiver | Optional TV service for extra controls and data |
| relay | Optional privately hosted TLS relay for a single household |
| helper | Optional home computer relay and Wake-on-LAN |

See [Control from anywhere](REMOTE.md) for mobile data, private networking, wake and pause instructions. No helper is required at home. Wallpaper and CineJoy integrations require compatible third-party TV apps. This repository does not include them.

## On your Android phone

1. Install **BRAVIA-Remote-3.5.apk** over your existing BRAVIA Remote. Keeping the old installation preserves a saved Google TV pairing.
2. Turn on your TV and join the same home Wi-Fi. Open BRAVIA Remote and choose your TV. If already paired, the remote opens automatically.
3. If prompted, enter the six characters Google TV shows. For the extra controls, match the short label shown on both devices and choose **Allow** on the TV with its physical remote. There is no second code to type.
4. On later visits, open the app within reach of the same Wi-Fi. It reconnects automatically and retries while the app is open. Your phone does not need a permanent foreground service.

If the TV does not appear, use **Enter address**. Check the TV’s current address in Network settings. Avoid guest Wi-Fi or isolated networks. A TV in deep standby might need its physical power button.

Tap the TV name to rename the room, reconnect, request a new Google TV code or forget the TV. Forgetting deletes this phone's pairing key. When BRAVIA Link is online it also disconnects the phone at the receiver. Google TV manages its own list of paired devices.

## Find your controls

- **Remote** has a D-pad, volume and channel rockers, playback, Back, Home, Mute and Input. Tap the volume number for a slider. Use Type with a TV text field selected. Numbers closes after five seconds. Assistant opens the TV assistant. More includes HDMI inputs, Guide, playback, sleep and wake.
- **Touchpad** uses swipes until pointer access is enabled. With access, slide to move, tap to click or hold for options. For **Gyro**, hold the pad and tilt the phone. Release to hide the pointer. Set the sensitivity under Appearance & controls.
- **Apps** lists launchable TV apps. Tap to launch or use the three dots for favorites, TV app info and locks. Edit changes the order. Without the receiver, this page has streaming shortcuts.
- **Activity** shows today and the past seven days of foreground app use, excluding the home launcher and system UI. Daily limits use this same measure. The TV runs the sleep timer while connected to Link when you set it. The fallback phone timer needs Wi-Fi and can be delayed.
- **Settings** includes appearance, vibration, alerts, wallpapers, live preview, TV permissions and family controls. The family PIN is separate from pairing. Enter the current PIN on the phone to change it. Unlocking an app on TV lasts 30 minutes. The 18+ warning is for CineJoy. Movie-by-movie parental guides are unavailable.
- **Wallpapers** edits a phone photo at 1920 × 1080 with fill, fit, glass blur, rotation, zoom and repositioning. The TV stores the result for the compatible home launcher. You can also import accessible TV and USB folders, choose a photo, remove it, or set rotation, dimming and shuffle.
- **Notifications** are optional. Android schedules background checks about every 15 minutes and may delay them. The app checks more often while open.

## TV permissions

BRAVIA Link runs in the background with no launcher entry. It handles the connection, device readings and actions that require TV access. The old dashboard and web control panel are gone. Use **Settings → TV permissions** in the phone app to open the corresponding Android screen on the TV. If Sony opens general settings, select the access listed below manually.

| Feature | What to enable on the TV |
| --- | --- |
| Free-moving pointer and app locks | Accessibility → BRAVIA Link Cursor & Lock |
| Visible pointer | Display over other apps for BRAVIA Link |
| Activity and daily limits | Usage access for BRAVIA Link |
| Titles and playback status | Notification access for BRAVIA Link playback |
| Import from TV or USB | Photos and videos for BRAVIA Link |

Only approve features you want. Keep the existing TV home accessibility service enabled. Android may ask for other permissions separately. App locks and sleep actions can display notices on TV. Live preview always requires Android approval for each session. Close it to stop. Protected streams can appear black, and some players hide title information. True Picture Off requires a compatible Sony IP Control configuration and a Sony pre-shared key. Use Dim TV if it is unavailable. HDMI audio and assistant support depend on the connected equipment.

## Package details

The phone APK is the only APK for the phone. **BRAVIA-Link-TV-3.5.apk** updates the existing **com.tvcontrol.hub** installation on the TV, preserving its data. It has no launcher icon. It starts on update and boot when the package is enabled. For a fresh installation, start the receiver by restarting the TV after installation or use the explicit start broadcast from an authorized Android debugging session.

Both Gradle projects use the local Android debug certificate for development releases. Use your own signing setup before distribution. These are private, non-debuggable release builds. The projects use Android SDK 34, Java 17 and Gradle 8.9. To rebuild, configure the local SDK using ANDROID_HOME or local.properties, then run gradlew.bat assembleRelease in each project. The signing key is not in the source archive.

### Permission setup

After Link connects, the remote shows missing TV permissions. Continue opens the relevant TV screen. Approve the requested access there, then continue on the phone. Later hides the card. Reopen it in Settings → TV permissions. Pairing never grants special Android access. Every new screen capture needs consent.

### Motion pointer

With BRAVIA Link accessibility and display-over-apps access enabled, open Gyro and aim the top edge of the phone at the TV. Turn your wrist left or right and raise or lower the tip. Tap the large pad to select. Hold it for at least 350 ms to reposition your wrist without selecting. Center returns the cursor to the middle. Pause suspends tracking. Without pointer permission, Gyro uses directional key steps.

Run the motion test from the phone folder with a JDK.

    javac -d build/motion app/src/main/java/com/tvcontrol/remote/AirMotion.java tests/AirMotionTest.java
    java -cp build/motion com.tvcontrol.remote.AirMotionTest
