#!/usr/bin/env bash
# Runs OfflineJourneyTest in the connected emulator against the disposable Jellyfin fixture. Its
# steps need the app to be closed and the server to go away in between, which a test can't do to
# itself, so every step is a run of its own. Screenshots end up in the directory given as argument.
set -euo pipefail

FIXTURE=http://127.0.0.1:8096
PROXY_PORT=8097
APP=dev.pschmitt.jollyfin.debug
RUNNER="$APP.test/androidx.test.runner.AndroidJUnitRunner"
TEST_CLASS=dev.pschmitt.jellyfin.OfflineJourneyTest

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

# The emulator reaches the fixture through the slow proxy, at the fixture's own address.
server_up() {
  adb reverse tcp:8096 "tcp:$PROXY_PORT"
}

server_down() {
  adb reverse --remove tcp:8096
}

# Has the fixture's admin stop 20 seconds into Sintel, so that Watch has a started title.
start_sintel() {
  local client='MediaBrowser Client="ci", Device="ci", DeviceId="ci", Version="1"'
  local login token user item

  login=$(curl -fsS "$FIXTURE/Users/AuthenticateByName" \
    -H "Authorization: $client" -H 'Content-Type: application/json' \
    -d '{"Username": "admin", "Pw": "adminpass123"}')
  token=$(jq -r .AccessToken <<<"$login")
  user=$(jq -r .User.Id <<<"$login")
  item=$(curl -fsS "$FIXTURE/Items?userId=$user&recursive=true&includeItemTypes=Movie&searchTerm=Sintel" \
    -H "Authorization: $client, Token=\"$token\"" | jq -r '.Items[0].Id')
  curl -fsS -o /dev/null "$FIXTURE/UserItems/$item/UserData?userId=$user" \
    -H "Authorization: $client, Token=\"$token\"" -H 'Content-Type: application/json' \
    -d '{"PlaybackPositionTicks": 200000000, "Played": false}'
}

run_step() {
  local output

  echo "== $1" >&2
  output=$(adb shell am instrument -w -e class "$TEST_CLASS#$1" "$RUNNER")
  echo "$output"
  # am instrument itself succeeds even if the test fails.
  grep -q '^OK (1 test)' <<<"$output"
}

main() {
  local out=$1 rc=0

  python3 "$here/slow-proxy.py" "$PROXY_PORT" 8096 60000 &
  proxy_pid=$!
  trap 'kill "$proxy_pid"' EXIT
  start_sintel
  server_up

  {
    run_step step1_pauseADownload &&
      adb shell am force-stop "$APP" &&
      run_step step2_pausedDownloadAfterRestart &&
      server_down &&
      run_step step3_workOfflineAndBack &&
      server_up &&
      run_step step4_goOnlineAndFinishTheDownload
  } || rc=$?

  mkdir -p "$out"
  adb pull "/sdcard/Android/data/$APP/files/e2e-screenshots/." "$out" || true
  return "$rc"
}

main "$@"
