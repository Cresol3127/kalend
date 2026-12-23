# Contributing

Thanks for taking a look. Bug reports and small, focused pull requests are
welcome. This is a solo-maintained project, so please be patient with reviews.

## Ground rules

- Keep changes focused, and use conventional commit messages.
- Run `./gradlew check` before opening a pull request or committing.
- Add or update tests for core behavior and regressions.
- For every UI change, run the GUI parity harness in a private high-numbered
  Xvfb display (see [`scripts/parity/README.md`](scripts/parity/README.md)),
  look at a screenshot yourself, and keep the screenshot path in the commit
  notes. Keep test screenshots outside the repository under
  `/tmp/opencode/parity/`.
- Never use real Radicale collections as test fixtures. Use only the explicitly
  provisioned `calendula-test` collection.
- Update `CHANGELOG.md` for user-visible changes.

## Branches and review

Work on a focused branch and keep commits small. There is no CI or tagged
release process right now, so everything is checked locally and merged by hand.
Please don't add workflows, version tags, or release notes unless that has been
discussed first.
