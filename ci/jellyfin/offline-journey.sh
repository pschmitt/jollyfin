#!/usr/bin/env bash
# Runs OfflineJourneyTest in the connected emulator against the disposable Jellyfin fixture. Its
# steps need the app to be closed and the server to go away in between, which a test can't do to
# itself, so every step is a run of its own. Screenshots end up in the directory given as argument.
set -euo pipefail

PROXY_PORT=8097

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
# shellcheck source=ci/jellyfin/journey-lib.sh
source "$here/journey-lib.sh"

main() {
  local out=$1 rc=0

  python3 "$here/slow-proxy.py" "$PROXY_PORT" 8096 60000 &
  proxy_pid=$!
  trap 'kill "$proxy_pid"' EXIT
  sign_in
  start_sintel 20
  server_up "$PROXY_PORT"

  {
    run_step OfflineJourneyTest step1_pauseADownload &&
      adb shell am force-stop "$APP" &&
      run_step OfflineJourneyTest step2_pausedDownloadAfterRestart &&
      server_up &&
      run_step OfflineJourneyTest step2_playPausedDownload &&
      start_sintel 20 &&
      server_up "$PROXY_PORT" &&
      run_step OfflineJourneyTest step2_playRunningDownload &&
      start_sintel 20 &&
      server_down &&
      run_step OfflineJourneyTest step3_workOfflineAndBack &&
      run_step OfflineJourneyTest step3_nothingToPlay &&
      server_up "$PROXY_PORT" &&
      run_step OfflineJourneyTest step4_goOnlineAndFinishTheDownload
  } || rc=$?

  pull_screenshots "$out"
  return "$rc"
}

main "$@"
