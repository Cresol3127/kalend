# Contributing

## Report a problem

Tell us what you did, what you expected and what happened. Include the Git
commit, Linux distribution and desktop, and whether you used a local or CalDAV
calendar. For layout problems, include window size and display scaling.
Use made-up events and remove account details. [Report security issues privately](SECURITY.md).

## Make a change

Use a focused branch and conventional commits. The [architecture](docs/DESIGN.md)
explains where code lives. For interface changes, check the
[Android comparison](docs/PARITY.md) first. The reference source is optional:

```sh
git submodule update --init --recursive upstream/calendula
```

Add a failing test for the behavior, make the change, then run:

```sh
./gradlew ktlintFormat check
```

[GitHub Actions](.github/workflows/check.yml) also runs `check` on pushes and
pull requests. Update [the changelog](CHANGELOG.md) for user-visible changes.
Please discuss new workflows, version tags and release notes first.

## Test safely

- For every UI change, run the GUI parity harness in a private high-numbered
  Xvfb display (see [`scripts/parity/README.md`](scripts/parity/README.md)),
  look at a screenshot yourself, and keep the screenshot path in the commit
  notes. Keep test screenshots outside the repository under
  `/tmp/opencode/parity/`.
- Never use real Radicale collections as test fixtures. Use only the explicitly
  provisioned `calendula-test` collection.
- The default suite uses mock HTTP. Leave `CALDAV_LIVE_URL`, `CALDAV_LIVE_USER`
  and `CALDAV_LIVE_PASSWORD` unset unless running the opt-in integration test.

<details>
<summary>Run the optional CalDAV round trip</summary>

Read [sync safety](docs/SYNC.md) first. Use a disposable, authenticated
loopback server and verify that the exact collection path in
[the test](core/src/test/kotlin/de/cresol/calendula/core/caldav/CalDavLiveIntegrationTest.kt)
is empty. The test creates, updates and deletes an event, including a
stale-ETag check. Supply credentials through the environment.

```sh
CALDAV_LIVE_URL=http://127.0.0.1:5233 \
  ./gradlew :core:test --tests '*CalDavLiveIntegrationTest*' --rerun-tasks
```

</details>
