Status: filed

# Phase 1: launcher core

### Issue: Scaffold the project (#1)
Description: Create the Breu Kotlin + Compose app (`dev.migpbor.breu`), version catalog, Spotless/ktlint, a debug build that shows “Hello”.
Specs: docs/ARCHITECTURE.md (Stack), docs/VERIFICATION.md (CI gates)
Depends on: none
Acceptance criteria:
- [ ] `./gradlew check` passes locally and in CI
- [ ] CI workflow runs build, format, lint and unit tests on every PR

### Issue: Register as a Home app (#2)
Description: Declare the HOME intent filter and add a button that requests the Home role.
Specs: docs/PRD.md (F1)
Depends on: Scaffold the project
Acceptance criteria:
- [ ] After choosing it as default, pressing Home on the S25 opens the launcher
- [ ] Pressing Home while on the launcher does not recreate the screen

### Issue: Theme tokens (#3)
Description: Grayscale-only tokens for a dark (true black) and a light paper theme, typography scale, spacing tokens, and the color policy for covers, icons and images; dark is the default.
Specs: docs/PRD.md (F5), docs/ARCHITECTURE.md (Packages)
Depends on: Scaffold the project
Acceptance criteria:
- [ ] A preview screen shows all text styles in both themes
- [ ] Roborazzi screenshots recorded for both themes

### Issue: Module contract and layout store (#4)
Description: Define the module interface (id, name, settings schema with battery impact, permissions, Composable), the registry and the serializable layout (pages or tabs → module instances), saved in DataStore.
Specs: docs/ARCHITECTURE.md (Module contract), docs/VERIFICATION.md (CI gates)
Depends on: Scaffold the project
Acceptance criteria:
- [ ] Unit tests: layout round-trips through JSON; an unknown module id is skipped, not a crash
- [ ] A layout with zero app-access modules is rejected and repaired with the app list
- [ ] Konsist runs in `./gradlew check` and enforces the architecture rules in docs/VERIFICATION.md

### Issue: Navigation host (#5)
Description: Render the layout as swipeable pages or as bottom tabs, switchable in settings; default layout from the PRD.
Specs: docs/PRD.md (F3, Default layout)
Depends on: Theme tokens, Module contract and layout store
Acceptance criteria:
- [ ] Screenshots of both navigation styles in dark and light
- [ ] Switching style keeps every module and its settings

### Issue: App list data source (#6)
Description: List launchable apps with `LauncherApps`, sorted by label, updated when apps install or uninstall.
Specs: docs/ARCHITECTURE.md (Constraints)
Depends on: Scaffold the project
Acceptance criteria:
- [ ] Unit tests cover sorting, accents in labels and duplicate labels
- [ ] Returns a sealed result; no exception reaches the UI
- [ ] Uses a `<queries>` element; the manifest does not request `QUERY_ALL_PACKAGES`

### Issue: App list and search modules (#7)
Description: Niagara-style list in four styles chosen in the module’s settings: color icons, grayscale icons, plain text, or text with a bullet dot in the icon’s main color; a separate search module filters it; tap launches the app.
Specs: docs/PRD.md (F6)
Depends on: Theme tokens, Module contract and layout store, App list data source
Acceptance criteria:
- [ ] Typing filters the list ignoring case and accents
- [ ] Screenshots of all four styles in dark and light, with and without a search query

### Issue: Favorites module (#8)
Description: Long-press an app to pin or unpin it; pinned apps show first, order saved in DataStore.
Specs: docs/PRD.md (F6)
Depends on: App list and search modules
Acceptance criteria:
- [ ] Favorites survive an app restart
- [ ] Unit test for ordering and persistence

### Issue: Edit mode (#9)
Description: Long-press any page to enter edit mode: add a module from a list with a short description, remove one, drag to reorder, tap to open its settings.
Specs: docs/PRD.md (F4)
Depends on: Navigation host, App list and search modules
Acceptance criteria:
- [ ] Every change survives a restart and shows up in the exported layout JSON
- [ ] The last app-access module cannot be removed; the UI says why in one line

### Issue: Optimized build for daily use (#10)
Description: Add a build type that is optimized and not debuggable, has the same package name and is signed with the debug key, for battery and speed measurements. Add the APK size gate to CI.
Specs: docs/VERIFICATION.md (CI gates, Battery check)
Depends on: Scaffold the project
Acceptance criteria:
- [ ] Installs over the debug build on the S25 and keeps the layout
- [ ] CI fails when the optimized APK grows more than 10% compared with main
