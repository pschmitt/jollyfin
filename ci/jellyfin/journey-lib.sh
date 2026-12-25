# shellcheck shell=bash
# Shared by the journeys in this directory. They drive the app in the connected emulator against
# the server on port 8096: the Jellyfin fixture, or the Silo one from ci/silo.

FIXTURE=http://127.0.0.1:8096
APP=dev.pschmitt.jollyfin.debug
RUNNER="$APP.test/dev.pschmitt.jellyfin.QuietTestRunner"
CLIENT='MediaBrowser Client="ci", Device="ci", DeviceId="ci", Version="1"'

# The emulator reaches the server at the server's own address, through the given port of the host.
server_up() {
  adb reverse tcp:8096 "tcp:${1:-8096}"
}

server_down() {
  adb reverse --remove tcp:8096
}

sign_in() {
  local login

  login=$(curl -fsS "$FIXTURE/Users/AuthenticateByName" \
    -H "Authorization: $CLIENT" -H 'Content-Type: application/json' \
    -d '{"Username": "admin", "Pw": "adminpass123"}')
  auth="Authorization: $CLIENT, Token=\"$(jq -r .AccessToken <<<"$login")\""
  user=$(jq -r .User.Id <<<"$login")
  sintel=$(film_id Sintel)
}

film_id() {
  curl -fsS "$FIXTURE/Items?userId=$user&recursive=true&includeItemTypes=Movie&searchTerm=$1" \
    -H "$auth" | jq -r '.Items[0].Id'
}

# usage: set_position FILM_ID SECONDS
set_position() {
  curl -fsS -o /dev/null "$FIXTURE/UserItems/$1/UserData?userId=$user" \
    -H "$auth" -H 'Content-Type: application/json' \
    -d "{\"PlaybackPositionTicks\": $(($2 * 10000000)), \"Played\": false}"
}

# Has the fixture's admin stop so many seconds into Sintel, so that Watch has a started title.
start_sintel() {
  set_position "$sintel" "$1"
}

sintel_position() {
  curl -fsS "$FIXTURE/UserItems/$sintel/UserData?userId=$user" -H "$auth" |
    jq '.PlaybackPositionTicks / 10000000 | floor'
}

# usage: run_step CLASS METHOD [-e KEY VALUE]...
run_step() {
  local output class=$1 method=$2

  shift 2
  echo "== $class#$method" >&2
  output=$(adb shell am instrument -w "$@" -e class "dev.pschmitt.jellyfin.$class#$method" "$RUNNER")
  echo "$output"
  # am instrument itself succeeds even if the test fails.
  grep -q '^OK (1 test)' <<<"$output"
}

pull_screenshots() {
  mkdir -p "$1"
  adb pull "/sdcard/Android/data/$APP/files/e2e-screenshots/." "$1" || true
}
