# First APK build

The Android project is built by the GitHub Actions workflow at `.github/workflows/android.yml`.

The workflow runs on pushes to `main` and can also be started manually from the Actions tab. It builds the debug APK at `app/build/outputs/apk/debug/app-debug.apk` and uploads it as the `MELYVN-Forex-Pro-debug` artifact.
