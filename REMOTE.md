# Control from anywhere

Pair with Google TV and approve BRAVIA Link once on the home network. The phone stores a key in Android Keystore and learns the paired receiver’s address. Keeping both applications installed preserves pairing across updates. Clearing app data, revoking access, or resetting a device may require another pairing.

## Automatic connections

On Wi-Fi the app first tries the local TV, then the saved remote route if necessary. On mobile data it starts with the remote route. Changes to the default network trigger reconnection while the app is open. Closing the app releases the remote session. Tap the room name to pause or resume. No helper code or Sony key is needed for normal remote controls.

Direct access uses the TV’s current IPv6 address. The phone tries the paired Google TV service and BRAVIA Link independently. It checks the saved identity for each service. If Google TV cannot be reached directly, the phone also tries its existing encrypted tunnel through Link. **Connected remotely** means Google TV controls are ready. **Linked · Basic controls** means Link answered first. Volume, media and installed apps can work through Link alone. Navigation through Link needs its accessibility service on the TV. Typing and some other keys require Google TV.

Both networks must support a reachable IPv6 route. The apps do not provision an external relay or change firewall settings. Do not open router ports for debugging, pairing or remote control. A changed TV address may require reopening BRAVIA Remote on home Wi-Fi with Link connected. Protected Sony picture functions require their own authorization.

## Test before leaving

Open **Settings → Control from anywhere → Test mobile data** while the TV is awake. The remote requests cellular data for its Google TV and Link control connections. Wi-Fi stays available for other apps. Try lowering the volume by one step and raising it again. These are real controls. Data charges may apply. Tap **End test** or leave the app to return to automatic connection. The test ends automatically after two minutes of control.

A saved address alone does not confirm reachability. If the test fails, check both connections and the TV’s current address. A mobile carrier or home firewall can block inbound traffic. A TV with its network shut down cannot receive direct wake requests. The app never turns off your firewall.

If the TV is showing its screensaver, try **Back** once. **More → Wake** is for standby and may have no effect if Android already considers the screen on.

## Wake from anywhere

Use BRAVIA Remote 3.15 or later with BRAVIA Link 3.14 or later. Wait for BRAVIA Link to connect. Open **Settings → Control from anywhere → Enable remote wake**. The TV remembers this setting for the approved phone. The screen can be off while the receiver keeps the TV available.

**Restricted** means Android can suspend the receiver in standby. Choose **Open TV energy settings** to check the available options. When supported, select **Increased → Always connected** and try the test below. Some TV firmware reserves standby networking for built-in services. [Android documents these restrictions](https://developer.android.com/reference/android/os/PowerManager#isLowPowerStandbyEnabled()). A successful connection right after pressing Power does not prove the TV stays reachable later.

On the tested Android 14 BRAVIA, Always connected still applied Android Low Power Standby to Link. An owner-approved change to the TV-wide Low Power Standby setting was also needed. This setting affects other running TV apps and may increase standby energy use. The APK does not change system policy. A TV firmware update, reboot or energy-mode change may restore the restriction. Recheck the phone’s standby status before relying on remote wake.

For an owner administering that model over an already authorized ADB connection, read the original value with `adb shell settings get global low_power_standby_enabled`. On the tested firmware, `adb shell settings put global low_power_standby_enabled 0` disabled the restriction. Restore a previous value of 1 with `adb shell settings put global low_power_standby_enabled 1`. If the original value was absent, restore the default with `adb shell settings delete global low_power_standby_enabled`. The TV’s Energy Modes menu is separate. No ADB session needs to stay connected during use.

BRAVIA Link requests processor time and, on Wi-Fi, keeps the radio active while the display is off. This consumes extra electricity. Link releases those requests when the TV becomes interactive, the service stops, the phone is unlinked or you select **Turn off remote wake**. Use that switch before turning off remote access if you want the lowest standby consumption. Pausing the phone connection alone leaves standby access enabled.

To test with no PC or relay, use mobile data with phone Wi-Fi off. Press **Power** once. Wait for **Standby**, close the phone app and wait several minutes. Reopen it, wait for **Standby** and press **Power** once more. Check that the screen lights up. If the phone already shows **Connected remotely**, check the TV before pressing Power again.

The TV needs mains power, a running receiver and a working network path. If the TV shuts down networking despite the setting, the app cannot wake it over the internet. Use the physical remote to bring it back online. A power cut, forced system shutdown or change of internet address can interrupt access.

### Deep turnoff

Open **More → Power options → Deep turnoff** or hold **Power**. Confirm only when someone can turn the TV on nearby. Once the receiver confirms the TV is awake and ready to skip its standby requests for this sleep cycle, the phone sends a single Power key. Android and the TV firmware control the processor and network shutdown. Other TV services can keep them active. This option never disables Wi-Fi or clears your paired device.

After the TV wakes, the stored remote wake preference applies again. Leave BRAVIA Remote open to retry automatically or reopen it later. **Pause connection** stops automatic reconnect until you select **Resume**.

### Nearby infrared power

On a phone with a compatible emitter, point the top of the phone at the TV and tap **IR** beside Power once. It sends Sony’s physical remote power toggle, which turns an awake TV off or wakes a sleeping TV. Wait for the screen to respond. **More → Power options → Infrared power → Send power on** sends an alternative wake-only signal. Infrared has no network acknowledgment. The app retries the saved network connection independently unless paused.

The phone sends Sony SIRC-12 TV commands. The optional emitter uses [Android ConsumerIrManager](https://developer.android.com/reference/android/hardware/ConsumerIrManager) and [Sony-compatible infrared timing](https://arduino-irremote.github.io/Arduino-IRremote/ir__Sony_8hpp_source.html). A local infrared signal requires line of sight. A distant phone cannot deliver it over mobile data to a TV with no live network connection.

## Access controls

**Turn off remote access** stops the phone using its saved remote route. **Forget TV** removes the paired profile. Older helper and relay routes remain compatible with existing profiles, but this version does not ask for setup codes.

## Preview and ratings
Preview opens a full-screen viewer. Request sharing from the phone, optionally with playback audio on Android 10 or newer. Select Allow on the TV prompt, then press Allow on your phone to send one Google TV OK press, or use the TV remote. Android requests consent for each session. Audio requires recording permission and compatible media. Tap the picture to expand or restore it. Close ends sharing. Protected apps can block capture. Parental guide shows available metadata and local notes. Google Search opens externally with the editable title and a query about nudity and scenes. Wallpapers manages saved photos and dimming. The chosen photo stays in place until you change it.
