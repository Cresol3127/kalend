# Contributing

## Development rules

- Use conventional commit messages and focused changes.
- Run `./gradlew check` before every commit.
- Add or update tests for core behavior and regressions.
- For every UI change, run the app on Hyprland workspace 6 or another numeric
  workspace greater than 5, inspect a screenshot, and keep the screenshot path
  in the commit notes. Keep test screenshots outside the repository.
- Never use real Radicale collections as test fixtures. Use only the
  explicitly provisioned `calendula-test` collection.
- Update `CHANGELOG.md` for user-visible changes.

## Branches and review

Work on `main`, or on a focused branch merged back into it. There is no CI and
no release process: do not add workflows, version tags, or release notes.
