# Afterglow

After each completed app change, bump the Android version and build and share the production APK for testing with `just build-apk`. Verify the staged APK's version and signature, then give the user the download link. When a push is requested, use the GitHub Actions build and `just ci-apk` instead of duplicating the local build.
