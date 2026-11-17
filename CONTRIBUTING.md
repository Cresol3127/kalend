# Contributing

## Development rules

- Use conventional commit messages and focused pull requests.
- Run `./gradlew check` before every commit.
- Add or update tests for core behavior and regressions.
- For every UI change, run the app on Hyprland workspace 6 or another numeric
  workspace greater than 5, inspect a screenshot, and include the screenshot
  path in the PR notes. Keep test screenshots outside the repository.
- Never use real Radicale collections as test fixtures. Use only the
  explicitly provisioned `calendula-test` collection.
- Update `CHANGELOG.md` for user-visible changes and add release notes for
  published versions.

## Pull requests

Keep `main` releasable. Use a focused branch, let CI pass, and squash-merge.
Release versions are tagged with SemVer and published with a matching
`docs/releases/<version>.md` note.
