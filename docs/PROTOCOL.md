# Linq protocol (v1)

The desktop app is the server. The phone is the client and always opens the connection.
Transport is plain HTTP on the local network (default port `48721`; if taken, the next free port up to `48741`).
All bodies are JSON (UTF-8). Unknown JSON fields are ignored. All paths start with `/api/v1`.

## Network rule
Every request, on every route, is refused with `403 {"error":"forbidden_network"}` unless the source address is
loopback or private: `127.0.0.0/8`, `::1`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`,
`fe80::/10`, `fc00::/7`. The emulator reaches the host at `10.0.2.2` and is seen by the server as `127.0.0.1`.

## Authentication
- Pairing returns a 256-bit random token (Base64URL, no padding, 43 characters). It is returned once.
  The server stores only its SHA-256 hash.
- Authenticated requests send `Authorization: Bearer <token>`. A missing, malformed, revoked or unknown token
  gives `401 {"error":"unauthorized"}`.
- Pairing the same `deviceId` again replaces its token (the old one stops working).

## Endpoints

| Method | Path | Auth | Request | Success |
|---|---|---|---|---|
| GET | `/health` | no | | `200 {"app":"linq","version":"0.1.0","deviceName":"MY-PC","serverId":"<uuid>"}` |
| GET | `/verify?nonce=<b64url>` | no (header `X-Linq-Device-Id`) | | `200 {"proof":"<b64url>"}`, see "Verifying a laptop" |
| POST | `/pair` | no | `{"pin":"123456","deviceId":"<id>","deviceName":"Pixel 8"}` | `200 {"token":"<token>","serverDeviceName":"MY-PC"}` |
| GET | `/me` | yes | | `200 {"serverDeviceName":"MY-PC","deviceId":"<id>"}` |
| DELETE | `/pair` | yes | | `204`, the calling device is unpaired |

| POST | `/items` | yes | `{"id":"<uuid>","createdAt":<ms>,"type":"TEXT","text":"hi"}` | `201 {"id":"<uuid>","syncSeq":7}` new, `200` same body if the id exists |
| GET | `/items?afterSeq=N&limit=L` | yes | | `200 {"items":[ItemDto...],"latestSeq":M,"hasMore":false}` |
| DELETE | `/items/{id}` | yes | | `200 {"id":"<uuid>","syncSeq":8}` (also when already deleted), `404 not_found` if unknown |
| PUT | `/items/{id}/file` | yes | raw bytes (streamed) | `200 {"id":"<uuid>","syncSeq":9}` |
| GET | `/items/{id}/file` | yes | | `200` raw bytes with `Content-Type`, `Content-Length`, `Content-Disposition: attachment` |
| WS | `/ws` | yes (Bearer on the upgrade) | optional header `X-Linq-Device-Name` | event stream, see "Events" |

### `ItemDto`
`{"id","createdAt","source":"PHONE|LAPTOP","type":"TEXT|LINK|IMAGE|FILE","text"?,"deletedAt"?,"syncSeq"?,"fileName"?,"mimeType"?,"sizeBytes"?}`.
A tombstone has `deletedAt` and no content. IMAGE and FILE items carry `fileName`, `mimeType`, `sizeBytes`; their
bytes are fetched with `GET /items/{id}/file`. For a FILE the `mimeType` in the metadata is the real type.

### `POST /items` rules
- `type` must be `TEXT`, `LINK`, `IMAGE` or `FILE`, else `400 unsupported_type`.
- IMAGE and FILE: `fileName` required, `sizeBytes` 1 to 25 MB (`0` gives `400 empty_file`, more gives
  `413 file_too_large`), no `text`. IMAGE needs a `mimeType` starting with `image/` (else
  `415 unsupported_media_type`). A FILE `mimeType` is taken as sent but normalized to lower-case `type/subtype`
  without parameters; missing, blank or invalid becomes `application/octet-stream`. FILE bytes are never sniffed.
- File names are sanitized: path parts are dropped (`/` and `\`); control characters, `<>:"|?*` and invisible
  direction or zero-width marks (for example U+202E) are removed; runs of dots collapse; leading dots and trailing
  dots and spaces are trimmed; reserved Windows names (`CON`, `PRN`, `AUX`, `NUL`, `COM0`-`COM9`, `LPT0`-`LPT9`, also
  with an extension) get a `_` prefix; the name is cut to 200 characters and 240 UTF-8 bytes, keeping the extension.
  An empty result becomes `file`.
- A file row is stored without a `syncSeq` and stays
  invisible (UI, `GET /items`, events) until its bytes arrive. The answer is `201 {"id","syncSeq":null}`; a repeat
  answers `200` with the current `syncSeq` (null until the upload finished).
- `id` must be a UUID, `text` non-blank and at most 1 MB (UTF-8) else `413 payload_too_large`, `createdAt` >= 0.
  A `createdAt` more than 1 day in the future is replaced by the server's time. Body limit: 2 MB + 64 KB.
- The server ignores the client's TEXT/LINK choice and detects links itself. The source is always `PHONE`.
- Idempotent by `id`: a repeated POST (including for an item that was deleted since) changes nothing and returns
  the stored `syncSeq` with `200`.

### `PUT /items/{id}/file` rules
- Streams the body to a temp file and moves it into place atomically. This route has its own 25 MB limit and is not
  subject to the 1 MB JSON limit.
- `Content-Length` over 25 MB or over the declared `sizeBytes`: `413 file_too_large` before reading. Without a length,
  the upload is aborted (partial file deleted) the moment it passes the declared size: `413 file_too_large`.
  Fewer bytes than declared: `400 incomplete_upload`.
- Before reading, the desktop checks that its disk has room for the declared size plus 50 MB, else
  `507 insufficient_storage`.
- IMAGE only: the first bytes must be PNG, JPEG, WebP, GIF or BMP, and the header must say at most 100 megapixels
  (only the header is read, never the pixels): else `415 unsupported_media_type`. The stored `mimeType` is the
  sniffed one. FILE bytes are stored as they are.
- On success the item becomes READY and gets the next `syncSeq` in one statement, which publishes it to events and
  `GET /items`. `200 {"id","syncSeq"}`. A PUT for an item that is already READY drains the body and answers the same.
  Unknown id: `404 not_found`. Deleted id: `410 gone`.

### `GET /items/{id}/file` rules
`404 not_found` when the item is unknown or its bytes are not stored (READY) yet, `410 gone` when deleted.
- `Content-Type`: for IMAGE the sniffed image type; for FILE always `application/octet-stream`, except
  `application/pdf`, which is kept.
- `Content-Disposition: attachment; filename="<ASCII fallback>"; filename*=UTF-8''<percent-encoded name>` (RFC 6266
  and RFC 5987). In the fallback, non-ASCII characters, `"` and `\` become `_`.
- Always `X-Content-Type-Options: nosniff`.

### `GET /items` rules
`afterSeq` defaults to 0, `limit` defaults to 200 and is clamped to 1..500. Items and tombstones are ordered by
`syncSeq`. `hasMore` is true while the last returned `syncSeq` is below `latestSeq`. Non-numeric or negative
parameters give `400 bad_request`.

### Events (`WS /ws`)
- A missing or bad token is refused with `401` before the upgrade. Ping every 15 s, timeout 30 s, max frame 2 MB.
- The session cursor starts at the server's `latestSeq` when the socket opens. Every later change is sent in
  `syncSeq` order as JSON tagged by `"type"`:
  - `{"type":"item_created","item":ItemDto}`
  - `{"type":"item_deleted","id":"<uuid>","syncSeq":9,"deletedAt":<ms>}`
  - `{"type":"pong"}` in answer to the client's `{"type":"ping"}`.
- A phone that does not take an event within 10 s is disconnected. Unpairing a phone (on either side) closes its
  sockets.
- `X-Linq-Device-Name` (1 to 40 characters after trimming) renames the paired phone on the laptop.
### `GET /health` rules
`serverId` is the laptop's stable id (a UUID created on the first desktop run, never changed). Servers before M10 do
not send it; clients treat it as optional. The phone stores it with the pairing (taken from `/health` right after
`POST /pair`); a pairing made before M10 has no id ("unknown").

### Verifying a laptop (`GET /verify`)
A phone that finds its laptop at a new address (mDNS or the port scan) must not send its bearer token there until the
host proves it is the paired laptop:
- Request: `GET /api/v1/verify?nonce=<Base64URL, 16 to 32 random bytes>` with header `X-Linq-Device-Id: <deviceId>`.
  No `Authorization` header.
- Answer: `200 {"proof":"<Base64URL HMAC-SHA256(key = SHA-256(token) bytes, message = nonce bytes)>"}` with
  `Cache-Control: no-store`. The key is the raw 32 bytes of the token hash the laptop stores (it stores the hex form).
  The phone computes the same value from its own token and compares in constant time; only on a match does it use
  the host.
- An unknown or unpaired device id: `404 not_found`, after the same HMAC work with a throwaway key. A missing or
  malformed nonce or device id: `400 bad_request`.
- At most 30 requests per minute per source address: `429 rate_limited` with `retryAfterSeconds`. Nonce and proof
  are never logged.

### Discovery (mDNS)
The desktop announces itself when "Let my phone find this laptop automatically" is on (default):
- Service type `_linq._tcp`, instance name = the laptop name (control characters and dots removed, at most
  40 characters), port = the server port, one announcement per usable private IPv4 address (VPN, VM, Docker and
  loopback adapters are skipped).
- TXT: `v=1`, `id=<serverId>`, `name=<laptop name>`. Nothing else: no token, no PIN, no device list.
- A client accepts a record only with `v=1`, a UUID `id`, a port 1 to 65535 and at least one private (RFC 1918) IPv4
  address; IPv6 and link-local addresses are ignored. It prefers an address on the same subnet as one of its own
  networks, then any other RFC 1918 address.
- A discovered server is only a candidate: it is used after `GET /verify` succeeds.

### Finding a laptop that moved
When the saved host stops answering (unreachable, timeout, or not Linq), the phone probes `GET /health` on the same
host at ports `savedPort+1 .. savedPort+20` and then on the default range `48721 .. 48741` (the saved port itself is
skipped), at most 8 at a time, 400 ms each, and takes the first one whose `serverId` matches the saved one (any Linq
server when the saved id is unknown). That host must then pass `GET /verify`; only then is the new port saved.
### `POST /pair` rules
- `pin`: exactly 6 digits. `deviceId`: 1 to 64 of `A-Z a-z 0-9 . _ -`. `deviceName`: 1 to 64 characters after
  trimming, no control characters. Otherwise `400 bad_request`.
- The PIN is shown on the desktop, valid for 2 minutes, works once, and is replaced when pairing is started again.
- 5 wrong PINs in a row lock pairing for 60 s for everyone: `429 locked_out` with `retryAfterSeconds` and a
  `Retry-After` header. The PIN shown at that moment is discarded.
- At most 20 `POST /pair` requests per minute per source address: `429 rate_limited` with `retryAfterSeconds`.
- JSON bodies larger than 1 MB: `413 payload_too_large`.

## Errors
Every error is `{"error":"<code>","retryAfterSeconds":<int, optional>}`. Bodies never contain stack traces or
exception messages.

| Code | HTTP | Meaning |
|---|---|---|
| `wrong_pin` | 403 | PIN does not match the active PIN |
| `pin_expired` | 410 | No active PIN, or it expired or was already used |
| `locked_out` | 429 | Too many wrong PINs, wait `retryAfterSeconds` |
| `rate_limited` | 429 | Too many pairing requests from this address |
| `unauthorized` | 401 | Missing or invalid bearer token |
| `forbidden_network` | 403 | Source address is not private or loopback |
| `payload_too_large` | 413 | Body exceeds the limit (1 MB JSON, later 25 MB files) |
| `bad_request` | 400 | Malformed JSON or invalid fields |
| `unsupported_type` | 400 | Unknown item type |
| `unsupported_media_type` | 415 | Not a supported image, or over 100 megapixels |
| `file_too_large` | 413 | File over 25 MB or over its declared size |
| `incomplete_upload` | 400 | Fewer bytes arrived than declared |
| `empty_file` | 400 | A file of 0 bytes was declared |
| `insufficient_storage` | 507 | The receiving disk has less free space than the file plus 50 MB |
| `gone` | 410 | The item was deleted |
| `not_found` | 404 | Unknown route |
| `internal_error` | 500 | Unexpected server error (details are only in the desktop log) |

## Sync (sequence and tombstones)
- The desktop is the authority. It numbers every change it stores (create or delete, including changes that came
  from the phone) with `syncSeq = max(syncSeq) + 1`, assigned in the same SQL statement as the write.
  `createdAt` is display-only. Debug sample items are `localOnly`: never numbered, listed or sent.
- Deleting is a soft delete: `deletedAt` is set, content and file are removed, the row stays until the 7-day
  cleanup. A tombstone always wins over a live copy of the same `id`, in either arrival order.
- **Phone cursor** (`lastSyncCursor`) = the highest `syncSeq` the phone has *received* (pull page or event).
  It never moves on the ack of the phone's own POST, because lower numbers may not have arrived yet.
- **Connect order** on the phone:
  1. Open `WS /ws` (the session cursor starts at the server's `latestSeq` at that moment).
  2. Pull `GET /items?afterSeq=<cursor>&limit=200` page by page until `hasMore` is false, applying each item
     idempotently and saving the cursor after each page. Events that arrive meanwhile wait in the socket.
     If `latestSeq` is below the cursor (the laptop's data was reset), the phone pulls again from 0.
  3. Push pending items one at a time in `createdAt` order: `POST /items` for new TEXT/LINK items, then store
     the returned `syncSeq` and mark the item SYNCED. `DELETE /items/{id}` for tombstones that have a `syncSeq`
     (`404` counts as done). A tombstone without a `syncSeq` (created and deleted before it was ever sent) is
     not sent. `400`/`413` mark the item FAILED; network errors keep it PENDING for the next connection.
  4. Apply live events and advance the cursor.
- Items can arrive twice (pull and event, or the server echoing the phone's own item): applying is idempotent,
  and an echo only fills in the phone item's `syncSeq`.
- Reconnect: exponential backoff 1 s, 2 s, 4 s ... capped at 30 s, +-20 % jitter, reset after a successful
  connect. App resume, network available and new local items retry at once. A `401` anywhere clears the
  phone's pairing.
- **Files** (IMAGE and FILE alike): the phone POSTs the metadata, then PUTs the bytes, and only then marks the item
  SYNCED with the returned `syncSeq`. A failed PUT (network) keeps it PENDING; the next connection POSTs again
  (idempotent) and repeats the PUT. `400`/`413`/`415`/`507` mark it FAILED. Uploads run one at a time beside the text
  pusher, so text is never held up by a big file.
- The phone stores a received file item as MISSING (a placeholder), advances the cursor as usual, and downloads the
  bytes (at most 2 at a time); every connection re-queues all MISSING items. After the bytes are stored (and the
  thumbnail made) the item becomes READY; only then is it announced (notifications). `404`/`410` drop it quietly (the
  tombstone follows), `413`/`415` mark it FAILED, network errors leave it MISSING for the next connection. Before a
  download starts, the phone checks its own free space (file size plus 50 MB); if it is short, the item is marked
  FAILED with `insufficient_storage` and the other downloads go on. Retry puts it back to MISSING.
- There are no resumable ranges in v1: a transfer cut by a network drop starts again from byte 0 on the next
  connection.
- Deleting an item stops its running transfer and removes the partial file.
- File transfers have a 4 s connect timeout and a 30 s idle timeout but no total time limit.
