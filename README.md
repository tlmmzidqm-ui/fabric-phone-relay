# Fabric Phone Relay

This standalone Node.js 24 service connects iOS 27 Phone clients. It handles authenticated WebSocket connections, presence, queued messages, blocking, group permissions and live call audio.

## Render settings

| Setting | Value |
| --- | --- |
| Service type | Web Service |
| Runtime | Node |
| Root directory | Leave blank if this folder is the repository root |
| Build command | `npm ci` |
| Start command | `npm start` |
| Health check | `/` |
| Environment variable | `DATA_PATH=./data/relay.sqlite` |

When deploying the full mod repository, set the root directory to `relay`. Render supplies `PORT`. Use the service's `wss://` address in the phone settings. For durable queued messages, attach a persistent disk to a paid service and point `DATA_PATH` at a file on that disk.

Deploy `server.js` and `groups.js` together. Update all clients to the matching release for group calls and 48 kHz audio.

## Local development

Run `npm ci`, then `npm test`. Start the service with `npm start`. The default local address is `ws://localhost:3000`.

The relay can read messages and audio. Pending messages are stored in SQLite. Keep the database private.
