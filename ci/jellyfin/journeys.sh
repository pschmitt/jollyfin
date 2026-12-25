#!/usr/bin/env bash
# Runs all journeys one after the other, with the app installed and the server up. The emulator
# action runs every line of its script on its own, so this can't live in the workflow.
set -uo pipefail

APP=dev.pschmitt.jollyfin.debug

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

main() {
  local out=$1 rc=0

  adb logcat -G 16M
  "$here/playback-journey.sh" stream "$out/stream" || rc=1
  "$here/playback-journey.sh" background "$out/background" || rc=1
  # The next one signs in again, with the password.
  adb shell pm clear "$APP"
  adb shell pm grant "$APP" android.permission.POST_NOTIFICATIONS
  "$here/offline-journey.sh" "$out/offline" || rc=1
  "$here/playback-journey.sh" downloaded "$out/downloaded" || rc=1
  adb logcat -d >"$out/logcat.txt" || true
  adb shell dumpsys dropbox --print data_app_anr >"$out/anr.txt" || true
  return "$rc"
}

main "$@"
