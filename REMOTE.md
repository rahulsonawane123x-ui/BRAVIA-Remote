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

## Access controls

**Turn off remote access** stops the phone using its saved remote route. **Forget TV** removes the paired profile. Older helper and relay routes remain compatible with existing profiles, but this version does not ask for setup codes.

## Preview and ratings
Preview opens a full-screen viewer. Start sharing on the TV, optionally with playback audio on Android 10 or newer. Audio requires recording permission and compatible media. Tap the picture to expand or restore it. Close ends sharing. Protected apps can block capture. Parental guide shows available metadata and local notes. Google Search opens externally with the editable title and a query about nudity and scenes. Wallpapers manages saved pictures and timed rotation.
