# CI and the Android CLI

`.github/workflows/android.yml` builds and verifies the app on every push and
pull request to `main`, and on demand from the Actions tab.

## The pipeline

| Step | Command | What it proves |
| --- | --- | --- |
| Describe | `android describe --project_dir .` | Gradle configuration is valid and the variants/APK outputs are discoverable. |
| Build | `android build "?:app:assembleDebug" -- --console=plain` | The debug APK compiles with the pinned AGP, Kotlin and Compose versions. |
| Test | `./gradlew :app:testDebugUnitTest --console=plain` | The wire format, package parser, shell composer, DX7 codec, theory, physics and MIDI input tests pass. |
| Analyse | `android analyze <apk> --analysis basic` | The produced APK is well formed (manifest, DEX, resources, native libs). |
| Upload | `actions/upload-artifact@v4` | The APK and test reports are downloadable from the run. |
| Prerelease | `gh release create debug-<n> --prerelease` | Every build of `main` publishes the debug APK as a numbered GitHub prerelease (pull requests only upload the artifact). |
| Device smoke | `adb install` + `am start` on an emulator | The APK installs and launches without crashing; a screenshot and logcat are uploaded (main and manual runs, not pull requests). |

The prerelease job needs `contents: write` and runs only after the build job
passes; it tags the exact commit with `debug-<run number>` and attaches
`fm1-companion-debug.apk`, so a phone can install a build straight from the
Releases page. It checks the repository out first because `gh` resolves
`--target` through git, and it deletes a stale `debug-<n>` release before
creating one, so re-running a workflow is safe.

The SDK packages are installed through the Android CLI itself:

```bash
android sdk install platforms/android-37.0 build-tools/37.0.0 platform-tools
```

That keeps the CI and a developer machine on the same tool: no separate
`sdkmanager` invocation, and `android info sdk` exports the path Gradle uses.

## Run it locally

Windows (PowerShell):

```powershell
./scripts/ci.ps1
```

macOS / Linux:

```bash
./scripts/ci.sh
```

Both scripts assume `android` is on `PATH` (the Android CLI installer writes to
`$HOME/.local/bin`) and the project's JDK is available. They run exactly the
commands in the workflow, so a green local run and a green CI run mean the same
thing.

## Scaffolding a new checkout

The repository already contains the Gradle wrapper, version catalog and SDK
configuration. To scaffold a fresh Android project with the same tooling, use:

```bash
android create empty-activity \
  --name "My App" \
  --application-id com.example.myapp \
  --output ./my-app
```

For this project, the useful scaffolding commands are:

```bash
android describe --project_dir .   # variants and output paths
android preview list               # Compose @Preview functions
android preview render             # render previews to PNG, no device needed
```

No emulator is started by CI: the build and unit tests are the gate, which is
also how this project is verified on a machine that cannot host an AVD.
