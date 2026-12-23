# CalDAV and synchronization safety

## Endpoint selection

The default server origin is `http://127.0.0.1:5232`. Set
`CALENDULA_CALDAV_URL` to start the desktop app against a different origin.

Keep Radicale bound to loopback on the machine running it. If you need to reach
it from another device, put it behind an authenticated private network such as
Tailscale Serve; never configure Tailscale Funnel or a public reverse proxy for
this service.

## Collection safety

A real Radicale account can contain personal calendars. Development and
integration tests must create and use only the dedicated
`/collection-root/<test-account>/calendula-test/` collection. Test configuration must
fail closed if the target collection is not exactly that explicit test
collection. Never run write, delete, rename, or bulk-sync tests against any
existing collection.

Before any operation that could write to an existing account:

1. Create a fresh archive of the Radicale storage and configuration.
2. Copy it somewhere safe off the server and verify the copy.
3. Keep the verified archive until the change has been validated.

## Protocol behavior and implementation status

The `core` module currently supports `.well-known/caldav` discovery, principal
and calendar-home lookup, calendar listing, event `REPORT` reads, and
conditional `PUT`/`DELETE`. Creates use `If-None-Match: *`; updates and deletes
require the resource ETag in `If-Match`; HTTP 412 is surfaced as a conflict.
The iCalendar codec handles date-only, floating, UTC, and IANA-zoned schedules,
recurrence rules, recurrence IDs, and exception dates. Updates start from the
server's original resource so unmodeled properties and subcomponents such as
`VALARM` are retained.

The `CalDavClient` defaults to `CalDavWritePolicy.ReadOnly`. Desktop sessions
enable `CalDavWritePolicy.CollectionOnly` for server collections whose
`current-user-privilege-set` permits writes, while automated unit/live
integration tests remain locked to `CalDavWritePolicy.TestCollectionOnly`
(accepting only the exact `/collection-root/<test-account>/calendula-test/` path on the
configured origin). Endpoint and response URLs are constrained to that origin.
The desktop provides account settings under **Calendars → account overflow
menu → CalDAV account settings** (direct row if empty), configurable periodic
and on-demand CalDAV sync, immediate mutation push,
single-instance CLI routing (`--date`, `--new`, `--event`, `--sync`), and
reminder notifications through the Linux `org.freedesktop.Notifications`
service; cached events load at startup. Notification actions depend on the
notification server, and reminders require a running app instance. Opt-in
**Reliable delivery** installs an XDG autostart entry that launches the app with
`--background`. The default origin is `http://127.0.0.1:5232`;
`CALENDULA_CALDAV_URL` can provide an initial override. HTTP Basic credentials
are sent only after a same-origin challenge. The server URL and username are
stored in Java Preferences; the password is stored in the Linux Secret Service
through `secret-tool`, never in SQLite, preferences, logs, screenshots, or URLs.
OAuth remains unimplemented.

The SQLite store persists pending create/update/delete commands, their base
resource and ETag, retry counts, and conflict state. It projects pending
commands over cached events so local intent remains visible after restart. A
successful `PUT` must acknowledge the outbox item together with the returned
resource and ETag. A precondition failure (HTTP 412) is a conflict to resolve
with the user, not permission to overwrite. A sync attempt records retryable
HTTP failures and conflicts, but automatic retry scheduling, account
integration, and conflict-resolution UI are not implemented yet.

Credentials should be kept in the desktop secret store, never in SQLite,
configuration exports, logs, screenshots, or the Nix store.
