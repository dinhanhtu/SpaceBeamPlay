#!/usr/bin/env bash
# Builds the signed release APK with the key kept outside the repo (~/.android/centuryplay-release.*).
# One-time key (store and key share one password, kept in the .pass file):
#   umask 077; head -c 24 /dev/urandom | base64 | tr -d '=+/' > ~/.android/centuryplay-release.pass
#   keytool -genkeypair -keystore ~/.android/centuryplay-release.jks -alias centuryplay -keyalg RSA -keysize 4096 \
#     -validity 36500 -dname "CN=centuryplay, O=ninosh.us" -storepass "$(cat ~/.android/centuryplay-release.pass)" \
#     -keypass "$(cat ~/.android/centuryplay-release.pass)"
set -euo pipefail
cd "$(dirname "$0")"
SDK=${CENTURYPLAY_SDK:-$PWD/.sdk/libexec/android-sdk}
export ANDROID_HOME=$SDK
export CENTURYPLAY_KEYSTORE=${CENTURYPLAY_KEYSTORE:-$HOME/.android/centuryplay-release.jks}
export CENTURYPLAY_STORE_PASS=${CENTURYPLAY_STORE_PASS:-$(cat "$HOME/.android/centuryplay-release.pass")}
export CENTURYPLAY_KEY_ALIAS=centuryplay
./gradlew --no-daemon -Pandroid.aapt2FromMavenOverride="$SDK/build-tools/34.0.0/aapt2" testDebugUnitTest assembleRelease assembleLite assembleDormant
APK=app/build/outputs/apk/release/app-release.apk
"$SDK/build-tools/34.0.0/apksigner" verify --verbose --print-certs "$APK" | grep -E "Verifies|Verified using|certificate DN"
echo "$APK"; echo app/build/outputs/apk/lite/app-lite.apk app/build/outputs/apk/dormant/app-dormant.apk
