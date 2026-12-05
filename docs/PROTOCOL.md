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

Planned (M5+), see "Sync":
`GET /items?afterSeq=N&limit=L`, `POST /items`, `DELETE /items/{id}`, `PUT|GET /items/{id}/file`, `WS /ws`.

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
- The desktop numbers every change it stores (create or delete, including changes that came from the phone) with
  `syncSeq = max(syncSeq) + 1`, assigned in the same SQL statement as the write. The phone's cursor
  (`lastSyncCursor`) is the highest `syncSeq` it has received. `createdAt` is display-only.
- Items carry `syncSeq` (null on the phone until acknowledged) and `deletedAt` (tombstone).
- Deleting is a soft delete: `deletedAt` is set, content and file are removed, the row stays until the 7-day cleanup.
  A tombstone always wins over a live copy of the same `id`.
- `GET /items?afterSeq=N&limit=L` returns `{"items":[...],"latestSeq":M}`: items and tombstones with
  `syncSeq > N` in `syncSeq` order. The client repeats with the last returned `syncSeq` until it reaches `latestSeq`.
- Creating or deleting returns the assigned `syncSeq`. The phone stores it and marks the item `SYNCED`.
- WebSocket events `item_created` and `item_deleted` carry the item (or tombstone) including `syncSeq`.
  A client that sees a gap reloads with `GET /items?afterSeq=<cursor>`.
