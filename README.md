# iOS-style Phone for Minecraft

Client-side Fabric phone mod for Minecraft 26.2 and 26.3, with a Node.js WebSocket relay. The phone includes messaging, voice calls, FaceTime, World hosting, and YouTube.

## Install

Use Java 25 and Fabric Loader for the matching Minecraft version. Put the matching `ios27phone-fabric-26.2-0.26.1.jar` or `ios27phone-fabric-26.3-0.26.1.jar` in `mods/`. Install only one phone JAR. Open **Phone** on the title screen or press **F9** in a world. Unlock the phone and finish audio and relay setup. Change the key in Minecraft Controls or Phone Settings.

Every player must use the same relay URL in Phone Settings. The default is `wss://fabric-phone-relay.onrender.com`. Messaging and calls work across servers without a server mod or Simple Voice Chat.

## FaceTime

Start or accept a direct call, then open FaceTime from the phone or the call controls. Audio continues during video. Use **Mute**, **Unmute**, and **End call** as needed.

- **Front** opens the local webcam through an isolated Chrome or Edge process. Selecting it authorizes camera capture for the call. Your operating system must allow camera access.
- **Face** switches Minecraft to the front-facing third-person view.
- **Spectate** shares your current game view. Choose **Return to game** to send the view. The other person watches inside FaceTime without joining your server. They cannot independently move the camera or interact with the world.
- **Camera off** stops sharing. Menus and chat screens are not shared. The game view can include the HUD and on-screen chat. Video is low-resolution and designed for a lightweight live preview.

A webcam requires a supported local browser and an available camera. Game capture depends on the Minecraft graphics environment. Video is available on direct calls.

## World hosting

Open a singleplayer world, open **World**, and choose **Host World**. Copy the invite and share it privately. Hosting uses an outbound connection to the relay, so players can join over the internet without being on the same Wi-Fi or forwarding a router port. The host must keep Minecraft running and connected. The invite is a bearer secret. Anyone who has it can attempt to join.

Guests on the same Minecraft version can enter the invite in **World → Join World**. A guest can also use the standalone `phone-world-guest.jar` with vanilla Minecraft Java and no phone mod. Run this command with Java 25, replacing the invite and relay URL as needed.

```sh
java -jar phone-world-guest.jar <32-character-invite> wss://fabric-phone-relay.onrender.com
```

Keep the bridge open and use Minecraft Java **Direct Connection** to join `127.0.0.1:25565`. An optional third argument selects a different local port.

For different vanilla protocol versions, use **ViaProxy account setup** in World, sign in with your own Minecraft account in the ViaProxy window, close that window, then choose **Join other version**. This explicitly downloads a SHA-256-verified ViaProxy 3.5.1 release and runs it locally. Account data is managed by ViaProxy under `config/ios27phone/viaproxy/`. The host still performs normal Minecraft authentication. Version translation depends on ViaProxy's supported protocols. Custom modded blocks, items, registries, and gameplay can require matching versions and mods. Translation cannot guarantee compatibility with arbitrary modpacks.

Guests without the phone mod can also run [ViaProxy](https://github.com/ViaVersion/ViaProxy) separately. First sign into ViaProxy with your own account. With the guest bridge listening on port 25565, start ViaProxy with `java -jar ViaProxy-3.5.1.jar cli --bind-address 127.0.0.1:25566 --backend-address 127.0.0.1:25565 --auth-method ACCOUNT --minecraft-account-index 0`, then connect Minecraft to `127.0.0.1:25566`.

## YouTube

The YouTube app opens the real YouTube site inside an isolated Chrome or Edge process. Browse videos and Shorts, search, scroll, and use the on-page playback controls. **Expand** switches to a landscape view with a search bar. **Retry** restarts the browser session if it disconnects.

On Windows, **Download browser** can install Chrome for Testing from Google's official release feed when no supported browser is found. The download can be large. On other platforms, install Chrome or Chromium, or set `-Dios27phone.browser=/path/to/browser`. Playback, consent, sign-in and regional availability are controlled by YouTube. Some videos or sign-in flows may be restricted. YouTube does not require Graphene. The mod does not extract video streams.

## Phone settings and updates

Contacts can be deleted in the contact editor. Deleting a contact preserves conversation history under the phone number. Groups disappear locally after the relay confirms leaving or deletion. The idle Dynamic Island is off by default and can be enabled in **Settings → Display settings**. Notifications and calls still appear.

The optional dependency updater checks Modrinth for compatible stable Graphene and Fabric API releases, verifies SHA-512 hashes, and stages available JARs for the next launch. Disable it in **Settings → Updates** if you manage these mods yourself. Updating Fabric API can affect other mods.

The phone updater checks [tlmmzidqm-ui/fabric-phone-relay](https://github.com/tlmmzidqm-ui/fabric-phone-relay) for a newer stable JAR matching the Minecraft version. It verifies the asset digest and Fabric metadata, then stages replacement after Minecraft exits. Fabric loads the new code on the next launch. To use a different repository, change **Phone → Settings → Updates**. GitHub release builds embed the publishing repository name automatically.

## Publish and deploy

Upload the contents of this repository to GitHub. Enable Actions and allow workflow write access to repository contents. To publish a release, set `mod_version` and `version` in `gradle.properties` to the same stable version and push a matching tag, such as `v0.26.1`. The workflow builds both mod JARs and publishes a GitHub Release.

Create a Render **Web Service** connected to the repository.

| Setting | Value |
| --- | --- |
| Runtime | Node |
| Root directory | `relay` |
| Build command | `npm ci` |
| Start command | `npm start` |
| Health check | `/` |
| Node version | 24 |
| Environment variable | `DATA_PATH=./data/relay.sqlite` |

The root `render.yaml` also supports Blueprint deployment. Use the deployed service's `wss://` URL in every player's phone settings. Render's default disk is ephemeral. For durable queued messages, attach a persistent disk and set `DATA_PATH` to a file on that disk, such as `/var/data/relay.sqlite`. Free services can sleep. The relay must be redeployed for FaceTime and World support.

## Build and test

Run `gradlew.bat build worldGuestJar` on Windows or `./gradlew build worldGuestJar` on macOS/Linux with JDK 25. Installable JARs are in `fabric-26.2/build/libs/` and `fabric-26.3/build/libs/`. The standalone bridge is in `build/libs/phone-world-guest.jar`. Files ending in `-sources.jar` are for development. Run `npm ci` and `npm test` inside `relay/` to test the relay.

`tests/browser/run-smoke.ps1 -Browser 'C:\Program Files\Google\Chrome\Application\chrome.exe'` tests local page rendering and mouse input. It uses the Gradle dependency cache and requires a JDK on PATH.

## Privacy

Identity keys, contacts, histories, blocked numbers and settings are stored under `config/ios27phone/`. Back up `identity.json` privately to retain the number. The relay can read messages, call audio, video frames and world traffic. TLS protects traffic in transit when using `wss://`. This project does not provide end-to-end encryption. Queued messages are stored in SQLite until delivered or expired.
