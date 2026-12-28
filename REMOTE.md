# Control from anywhere

Pair once at home. The phone keeps its Google TV key in Android Keystore. Approve BRAVIA Link on the TV for extras before leaving home. A different network, distance or a temporary loss of signal does not erase these keys. Uninstalling the app, clearing data, resetting the TV or removing its trust may require pairing again.

## TV-hosted mode

Version 3.3 uses BRAVIA Link as the server. Start with both devices on home Wi-Fi. Once Link has approved the phone, the phone learns the TV’s global IPv6 address if available. Existing helper users can choose **Settings → Control from anywhere → Use direct connection**. The TV checks the saved phone identity before accepting remote commands. Google TV control runs inside this connection. Keep debugging and pairing ports private.

With the TV awake, switch the phone to mobile data, reopen the app and test a volume change. A saved address alone does not prove the router permits inbound traffic. Direct access requires working IPv6 on both ends, a reachable TV listener on TCP 8765 and a current TV address. If the address changes, reopen the app at home. Do not disable your firewall. No route can wake a TV whose network is offline without separate hardware or an existing wake service.

## Optional private relay

For networks that block direct access, run relay/server.cjs on a trusted internet server with Node.js, a DNS hostname and a publicly trusted certificate. Use one instance per household. Set TLS_CERT to the full chain file, TLS_KEY to the private key file and BRAVIA_SECRET to 32 random bytes encoded as 64 lowercase hex characters. Keep secrets out of Git. Serve raw TLS on TCP 443 without HTTP termination. Use a supervised unprivileged process with a TCP port mapping if needed. Restart after certificate renewal.

On home Wi-Fi enter BR2:hostname:secret in **Control from anywhere**. The paired phone sends this setting to Link. Both apps must reach the relay. Treat the relay operator as trusted. The relay forwards encrypted Google TV and Link sessions and can observe connection metadata. Remove remote access on home Wi-Fi before retiring the server. No hosted relay comes with this repository.

## Preview and ratings

Preview opens a full-screen viewer. Start sharing on the TV, optionally with playback audio on Android 10 or newer. Audio requires recording permission and compatible media. Tap the picture to expand or restore it. Close ends sharing. Protected apps can block capture. Parental guide shows available metadata and local notes. Google Search opens externally with the editable title and a query about nudity and scenes. Wallpapers manages saved pictures and timed rotation.

## Everyday use

Open the app to reconnect. It tries your local TV and, if set up, the saved remote route. **Connected remotely** means a remote route is in use. Close the app to release the live connection without forgetting the TV.

- Tap the room name and **Pause connection** to stop reconnecting until you choose **Resume connection**.
- Use **Forget TV** only to remove pairing. This also removes your saved helper.
- When offline, tap **Power** to request a wake packet. Wait for the TV to connect. A sent packet does not prove the screen turned on.
- Live screen sharing still requires approval at the TV each time.

## One-time home helper setup

You need an awake computer on the TV's network with Node.js 20 or newer. The helper uses only built-in Node modules. It does not install a service, change your router or supply a VPN.

1. Arrange a trusted private connection from your phone to the home computer. An existing home VPN or a private mesh VPN works. Without this, mobile data cannot reach your home helper. Use a private IPv4 address for the helper. Restrict TCP 18765 to your own phone on that private network. Never publish the helper or forward any TV ports to the internet.
2. Reserve stable addresses for the home computer and TV. Find the MAC address of the TV's active Wi-Fi or Ethernet connection. On supported TVs enable Remote Start and network standby. The TV must have power and remain reachable in standby.
3. From the repository folder, replace the four placeholders below in order. The first address is where the phone reaches the PC over your private network. The second is the PC address on the TV's local network. With a routed home VPN they may be the same.
   
   ```text
   node helper/home.cjs init PRIVATE_PC_IP LAN_PC_IP TV_IP TV_MAC
   node helper/home.cjs code
   node helper/home.cjs start
   ```

4. Copy the private setup code into **Settings → Control from anywhere** and tap **Connect home helper**. The code is for this helper, separate from your TV pairing. Do not post it online. Keep the helper running. Run the start command again after restarting the PC.
5. Test with Wi-Fi disabled on the phone and your private network connected over mobile data. Reopen the app and wait for **Connected remotely**. Try a navigation key first, then test standby and wake while you can see the TV.

The helper stores its settings under the current user's home directory in `.bravia-home.json`. Treat that file as a password. To revoke a copied code, stop the helper, run `node helper/home.cjs rotate`, display the new code and restart. Removing remote access on the phone alone removes only the phone's local copy.

## Scope and troubleshooting

The helper checks a per-connection challenge using a randomly generated secret. It forwards the app's existing TLS sessions only to the configured TV on 6466 and 8765. Pairing on 6467 stays local. Wake-on-LAN uses the TV's network broadcast address. A TV in deep sleep, unplugged, isolated by the router, or without supported network standby may need its physical remote. A sleeping PC cannot relay traffic.

Use `node --test helper/home.test.cjs` to run the local protocol checks. They do not power on a physical TV.
