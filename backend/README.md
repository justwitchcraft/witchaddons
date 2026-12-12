# WitchAddons cosmetics backend

A small Go server for the mod's **Cosmetics** module (custom nickname, gradient colors, bold/italic,
visual height). It uses only the Go standard library and stores profiles in a JSON file.

## Endpoints

These match what the mod's `ApiClient` calls.

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/user/{uuid}` | One player's profile, `404` if they have none. |
| `POST` | `/api/users/bulk` | Body `{"uuids": [...]}` (max 200), returns `{"<uuid>": profile}` for players that have one. |
| `GET` | `/api/users/cosmetics` | Every profile, keyed by UUID. |
| `POST` | `/api/user/sync` | Saves the caller's profile (see below). |
| `GET` | `/healthz` | Health check. |

A profile looks like this:

```json
{
  "uuid": "0f4b2c1e-9a3d-4e5f-8b7a-112233445566",
  "username": "Steve",
  "customNick": "Witchy",
  "colorStart": "#FF5555",
  "colorEnd": "#55FFFF",
  "isBold": true,
  "isItalic": false,
  "visualHeight": 1.0,
  "cosmetics": [],
  "updatedAt": 1765555200
}
```

### How saving is secured

`/api/user/sync` uses the same check Minecraft servers use, so players never send their token to
this server:

1. The mod calls Mojang's `session/minecraft/join` with its own access token and a random `serverId`.
2. The mod sends its profile plus that `serverId` to `/api/user/sync`.
3. The backend asks Mojang's `session/minecraft/hasJoined?username=…&serverId=…`. The profile is
   saved only if Mojang confirms the join **and** the UUID it returns is the UUID being saved.
   A `serverId` can only be used once.

Sent values are cleaned before saving:
- The nickname loses `§` codes and control characters and is cut to 20 characters. If it ends up
  empty, the Minecraft username is used.
- Colors must be `#RRGGBB`, otherwise they become `#FFFFFF`.
- `visualHeight` is limited to 0.5–2.0.
- The username stored is the one Mojang returns.

Players cannot give themselves items in `cosmetics`: that list is only changed through the admin API.

### Admin API

Enabled only when `ADMIN_TOKEN` is set. Send `Authorization: Bearer <ADMIN_TOKEN>`.

| Method | Path | Description |
|--------|------|-------------|
| `PUT` | `/api/admin/user/{uuid}/cosmetics` | Body `{"cosmetics": ["cape", ...]}`; IDs are `a-z 0-9 _ -`. |
| `DELETE` | `/api/admin/user/{uuid}` | Removes a profile. |

## Configuration

| Variable | Default | Description |
|----------|---------|-------------|
| `ADDR` | `:8080` | Listen address. |
| `DATA_DIR` | `./data` | Where `profiles.json` is kept. |
| `ADMIN_TOKEN` | *(empty)* | Enables the admin API. |
| `TRUST_PROXY` | `false` | Set to `true` behind a reverse proxy so rate limits use `X-Forwarded-For`. |
| `MOJANG_SESSION_URL` | `https://sessionserver.mojang.com` | Session server used for verification. |

Rate limits per IP: 240 reads per minute and 10 profile saves per minute.

## Running

```bash
cd backend
go test ./...
go run .
```

With Docker:

```bash
docker build -t witchaddons-backend backend
docker run -d -p 8080:8080 -v witchaddons-data:/data -e ADMIN_TOKEN=change-me witchaddons-backend
```

The mod talks to `https://…`, so put the server behind a reverse proxy with TLS (Caddy, nginx), set
`TRUST_PROXY=true`, and point `API_BASE_URL` in `src/main/java/net/livaddons/net/ApiClient.java` at
your domain.
