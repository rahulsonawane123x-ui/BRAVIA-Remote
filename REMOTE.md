# Control from anywhere

Pair with Google TV and approve BRAVIA Link once on the home network. The phone stores a key in Android Keystore and learns the paired receiver’s address. Keeping both applications installed preserves pairing across updates. Clearing app data, revoking access, or resetting a device may require another pairing.

## Automatic connections

On Wi-Fi the app first tries the local TV, then the saved remote route if necessary. On mobile data it starts with the remote route. Changes to the default network trigger reconnection while the app is open. Closing the app releases the remote session. Tap the room name to pause or resume. No helper code or Sony key is needed for normal remote controls.

Direct access requires working IPv6, a reachable TV on TCP 8765, and the TV’s current address. No external relay is provisioned. Do not expose Android debugging, pairing, or Google TV service ports. A changed home IPv6 address may require reopening the app on home Wi-Fi. Protected Sony picture functions require their own authorization. Already authorized Sony controls remain available.

## Test before leaving

Open **Settings → Control from anywhere → Test mobile data** while the TV is awake. This uses a small amount of cellular data. Only the test socket uses mobile data. The rest of the phone stays on Wi-Fi. The test verifies the saved Link and Google TV identities and reads the initial remote configuration. It sends no power or navigation commands.

A saved address alone does not confirm reachability. If the test fails, check both connections and the TV’s current address. A mobile carrier or home firewall can block inbound traffic. A TV with its network shut down cannot receive direct wake requests. The app never turns off your firewall.

## Access controls

**Turn off remote access** stops the phone using its saved remote route. **Forget TV** removes the paired profile. Older helper and relay routes remain compatible with existing profiles, but this version does not ask for setup codes.

## Preview and ratings
Preview opens a full-screen viewer. Start sharing on the TV, optionally with playback audio on Android 10 or newer. Audio requires recording permission and compatible media. Tap the picture to expand or restore it. Close ends sharing. Protected apps can block capture. Parental guide shows available metadata and local notes. Google Search opens externally with the editable title and a query about nudity and scenes. Wallpapers manages saved pictures and timed rotation.
