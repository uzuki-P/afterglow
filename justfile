app_id := "afterglow"
apk_output := "app/build/outputs/apk/release/app-release.apk"

# List available commands.
default:
    @just --list

# Build, install, and open the debug app on the connected device.
dev:
    ./gradlew :app:installDebug
    adb shell am start -n my.id.uzuki_p.afterglow/.MainActivity

# Build the debug APK and run lint.
check:
    ./gradlew :app:assembleDebug :app:lintDebug

# Build the production APK and stage it in _apk/.
stage-apk:
    #!/usr/bin/env bash
    set -euo pipefail
    ./gradlew :app:assembleRelease
    ver="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
    bash scripts/stage-artifact '{{apk_output}}' '{{app_id}}' "$ver" _apk

# Build and stage the production APK, then upload the staged copy.
build-apk: stage-apk
    #!/usr/bin/env bash
    set -euo pipefail
    staged="$(ls -t _apk/{{app_id}}-*.apk | head -1)"
    ~/docker/files/bin/share "$(pwd)/$staged"

# Wait for the GitHub Actions APK build of the pushed HEAD, save it in _apk/, and share it via Gokapi.
[linux]
ci-apk:
    bash scripts/ci-apk
