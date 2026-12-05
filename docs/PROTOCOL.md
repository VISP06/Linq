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
| GET | `/health` | no | | `200 {"app":"linq","version":"0.1.0","deviceName":"MY-PC"}` |
| POST | `/pair` | no | `{"pin":"123456","deviceId":"<id>","deviceName":"Pixel 8"}` | `200 {"token":"<token>","serverDeviceName":"MY-PC"}` |
| GET | `/me` | yes | | `200 {"serverDeviceName":"MY-PC","deviceId":"<id>"}` |
| DELETE | `/pair` | yes | | `204`, the calling device is unpaired |

| POST | `/items` | yes | `{"id":"<uuid>","createdAt":<ms>,"type":"TEXT","text":"hi"}` | `201 {"id":"<uuid>","syncSeq":7}` new, `200` same body if the id exists |
| GET | `/items?afterSeq=N&limit=L` | yes | | `200 {"items":[ItemDto...],"latestSeq":M,"hasMore":false}` |
| DELETE | `/items/{id}` | yes | | `200 {"id":"<uuid>","syncSeq":8}` (also when already deleted), `404 not_found` if unknown |
| WS | `/ws` | yes (Bearer on the upgrade) | optional header `X-Linq-Device-Name` | event stream, see "Events" |

`PUT|GET /items/{id}/file` follow in M8/M9.

### `ItemDto`
`{"id","createdAt","source":"PHONE|LAPTOP","type":"TEXT|LINK|IMAGE|FILE","text"?,"deletedAt"?,"syncSeq"?}`.
A tombstone has `deletedAt` and no `text`. File fields arrive in M8/M9.

### `POST /items` rules
- `type` must be `TEXT` or `LINK`, else `400 unsupported_type` (images and files in M8/M9).
- `id` must be a UUID, `text` non-blank and at most 1 MB (UTF-8) else `413 payload_too_large`, `createdAt` >= 0.
  A `createdAt` more than 1 day in the future is replaced by the server's time. Body limit: 2 MB + 64 KB.
- The server ignores the client's TEXT/LINK choice and detects links itself. The source is always `PHONE`.
- Idempotent by `id`: a repeated POST (including for an item that was deleted since) changes nothing and returns
  the stored `syncSeq` with `200`.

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
