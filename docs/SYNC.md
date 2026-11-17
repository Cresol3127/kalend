# CalDAV and synchronization safety

## Endpoint selection

- On the laptop: `http://127.0.0.1:5232`
- From another authenticated tailnet device:
  `https://nixbook.tailda9e14.ts.net:8443`

Radicale binds to loopback. Tailscale Serve is tailnet-only. Never configure
Tailscale Funnel or a public reverse proxy for this service.

## Collection safety

The existing Radicale account contains personal collections. Development and
integration tests must create and use only the new
`/collection-root/cresol/calendula-test/` collection. Test configuration must
fail closed if the target collection is not exactly the explicit test
collection. Never run write, delete, rename, or bulk-sync tests against the
existing three collections.

Before any future write to an existing account:

1. Create a fresh archive of Radicale storage and config.
2. Upload it to `official:backups/radicale/<timestamp>/`.
3. Run `rclone check` and confirm zero differences.
4. Keep the verified local archive until the change is validated.

The pre-development backup from 2026-11-17 is verified at
`official:backups/radicale/2026-11-17T2001`.

## Protocol behavior

The client will use CalDAV discovery (`.well-known/caldav`, principal and
calendar-home-set), `PROPFIND`, `REPORT`, conditional `PUT`/`DELETE`, ETags,
and iCalendar resources. Respect server URLs and TLS; do not assume that all
servers share Radicale's collection layout.

Pending writes belong in a local outbox. A successful `PUT` must preserve the
server's returned ETag. A precondition failure (HTTP 412) is a conflict to
resolve with the user, not permission to overwrite. Network errors must leave
pending changes available for retry.

Credentials should be kept in the desktop secret store, never in SQLite,
configuration exports, logs, screenshots, or the Nix store.
