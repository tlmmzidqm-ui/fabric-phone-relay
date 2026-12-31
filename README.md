# iOS-style Phone for Minecraft

Client-side Fabric phone mod for Minecraft 26.2 and 26.3, with a Node.js WebSocket relay. Players can message and call across servers using the same relay. No server mod or Simple Voice Chat is required.

## Install

Use Java 25 and Fabric Loader for the matching Minecraft version. Put the matching `ios27phone-fabric-26.2-…jar` or `ios27phone-fabric-26.3-…jar` in `mods/`. Install only one phone JAR. The optional dependency updater checks Modrinth for compatible stable Graphene and Fabric API releases, verifies SHA-512 hashes, and stages available JARs for the next launch. Disable it in **Settings → Updates** if you prefer to manage those mods yourself. Updating Fabric API can affect other mods. YouTube works independently of these optional mods.

Open **Phone** on the title screen or press **F9** in a world. Unlock the phone to see the apps. Change the key in Minecraft Controls or Phone Settings. Finish audio and relay setup on first use.

## YouTube

YouTube opens inside the phone using a separate Chrome or Edge process. The browser is independent of Minecraft and supports both game versions. On Windows, the app can download Chrome for Testing from Google's official release feed if no supported browser is found. Choose **Download browser** in the app. Installation and use do not require restarting Minecraft. The download can be large. On other platforms, install Chrome or Chromium, or set the JVM property `-Dios27phone.browser=/path/to/browser`.

The browser uses an isolated temporary profile and forwards clicks, scrolling and keyboard input. YouTube controls playback, consent, sign-in and regional availability. Some videos or sign-in flows may be restricted. Use **Expand** for a larger view and **Retry** if the browser disconnects. Browser pages can use your system's audio output. The mod does not download or extract video streams.

## Phone features

Contacts can be deleted from the contact editor. Deleting a contact preserves its conversation history under the phone number. Groups disappear locally after the relay confirms leaving or deletion. Older archived groups are removed during migration. Calculator is available from the home screen.

The idle Dynamic Island is off by default. Change it in **Settings → Display settings**. Notifications and calls still appear. Display and update preferences are saved in the Minecraft instance's `config/ios27phone/` directory.

## Updates and GitHub releases

The updater checks GitHub Releases for a newer stable JAR matching the Minecraft version. It verifies the GitHub asset's SHA-256 digest and Fabric metadata, stages the download, and starts a helper that replaces the installed JAR after Minecraft exits. The new code runs on the next launch. Fabric does not support replacing loaded mixins and classes in place. Updates are enabled by default once a release repository is configured.

For a locally built JAR, set **Phone → Settings → Updates** to your `owner/repository`. Use only a repository you trust. The included GitHub Actions workflow embeds the repository name in release builds automatically. If installing this version over an older mod, replace the old JAR once manually.

To publish, upload this project to GitHub, enable Actions, set `mod_version` and `version` in `gradle.properties` to the same stable version, then push a matching tag such as `v0.25.0`. The workflow builds both JARs, tests the relay and creates a GitHub Release. GitHub Actions needs permission to write release contents. Release asset names must retain the Gradle-generated names and GitHub must provide asset digests.

## Deploy the relay on Render

Push the full project to GitHub. Create a Render **Web Service** with these settings.

| Setting | Value |
| --- | --- |
| Runtime | Node |
| Root directory | `relay` |
| Build command | `npm ci` |
| Start command | `npm start` |
| Health check | `/` |
| Node version | 24 |
| Environment variable | `DATA_PATH=./data/relay.sqlite` |

The root `render.yaml` also supports Blueprint deployment. Set the same `wss://` relay URL in every player's phone settings. The default is `wss://fabric-phone-relay.onrender.com`. Render's default disk is ephemeral. For durable queued messages, attach a persistent disk and set `DATA_PATH` to a file on that disk, such as `/var/data/relay.sqlite`. Free services can sleep.

## Build locally

Run `gradlew.bat build` on Windows or `./gradlew build` on macOS/Linux with JDK 25. Installable JARs are in `fabric-26.2/build/libs/` and `fabric-26.3/build/libs/`. Files ending in `-sources.jar` are for development. Run `npm ci` and `npm test` inside `relay/` to test the relay.

`tests/browser/run-smoke.ps1 -Browser 'C:\Program Files\Google\Chrome\Application\chrome.exe'` tests local page rendering and mouse input after building. It uses the Gradle dependency cache and requires a JDK on PATH.

## Privacy

Identity keys, contacts, histories, blocked numbers and settings are stored under `config/ios27phone/`. Back up `identity.json` privately to retain the number. The relay can read messages and call audio. TLS protects traffic in transit when using `wss://`. This project does not provide end-to-end encryption. Queued messages are stored in SQLite until delivered or expired.
