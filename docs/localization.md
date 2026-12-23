# Localization and locale behavior

This is the baseline for language and formatting behavior in Calendula Desktop.
It is intentionally not a partial translation layer.

## Current behavior

- **Interface language:** English only. There is no in-app language picker.
  Settings shows this as read-only information.
- **Date and time formatting:** follows the operating system's formatting locale,
  detected once at startup with `Locale.getDefault(Locale.Category.FORMAT)` and
  passed explicitly through the UI. Month and weekday names, date order,
  first-day-of-week fallback, and automatic 12/24-hour fallback follow that
  locale; explicit first-day and clock-format preferences still take priority.
- **Changes require a restart:** changing the OS locale while the app is running
  is not picked up until the app is restarted.
- **Mixed-language display is expected:** OS-localized month and weekday names
  can appear beside English interface labels and controls. This is formatting
  localization, not a translated interface.

Settings displays the detected format locale, including its language tag, so it
is clear which locale the running JVM is actually using.

### Linux/JVM locale detection

OpenJDK on Linux typically resolves its initial default locale from `LC_ALL` and
`LANG` (with JVM locale properties able to override it) rather than treating a
standalone `LC_TIME` setting as the application locale. If changing only
`LC_TIME` does not change the locale shown in Settings, set `LANG` or `LC_ALL`
for the launch environment, or configure the JVM locale explicitly, and restart
the app.

## Why Android translations are not dropped in

The included upstream Android `values-*` XML files are Android string resources,
not Compose Desktop resources. They also cover Android-only screens, flows, and
terminology, and do not match this desktop implementation's backup/restore,
window navigation, dialogs, shortcuts, and notification integration. Copying
those XML files as-is would create missing references and a mix of translated
and untranslated screens.

A real localization pass must also handle plural categories, longer translated
labels, right-to-left layouts, localized dates inside translated sentences, and
screenshot/UI checks for each added locale.

## Future localization milestone

Full multi-language support is a separate milestone:

1. Move desktop UI strings into Compose Multiplatform resources
   (`composeResources`), then add an English baseline and selected locales.
2. Start with **follow the system locale at startup** rather than an in-app
   language switcher. On JVM/Desktop, default resource resolution typically
   follows `Locale.getDefault()`, and an explicit formatting locale still needs
   to stay consistent with the chosen language.
3. Add plural and formatted-resource handling, then review longer strings,
   right-to-left layouts, and keyboard/mouse layouts per locale.
4. Add a runtime language selector only if needed, using an app-level locale
   state rather than mutating the JVM default globally.

Upstream Calendula translations may be used as a starting point for a future
locale, provided the upstream copyright and MIT license notice are preserved.
See [`LICENSE`](../LICENSE) and [`NOTICE`](../NOTICE); the upstream Android
project is separately credited there and included under `upstream/calendula`.
