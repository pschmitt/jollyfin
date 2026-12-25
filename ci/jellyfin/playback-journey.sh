#!/usr/bin/env bash
# Runs PlaybackJourneyTest in the connected emulator and checks what the server knows afterwards.
#
# usage: playback-journey.sh stream|background|downloaded SCREENSHOT_DIR
#
# "stream" needs a freshly installed app and signs in, "background" needs one that is signed in and
# plays with the screen off, from Home and in picture-in-picture; "downloaded" goes on where
# offline-journey.sh ended, with Sintel on the phone. Every step runs, even after a failed one.
set -euo pipefail

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
# shellcheck source=ci/jellyfin/journey-lib.sh
source "$here/journey-lib.sh"

failed=()

step() {
  adb shell am force-stop "$APP"
  run_step PlaybackJourneyTest "$1" || failed+=("$1")
}

# The app reports in the background, so give it some time.
expect_progress() {
  local position

  for _ in $(seq 20); do
    position=$(sintel_position)
    # Sintel's trailer is 52 seconds long, and every play here starts at 10.
    if ((position > 11 && position < 52)); then
      echo "PASS $1: the server is at $position s"
      return
    fi
    sleep 3
  done
  echo "FAIL $1: the server is at $position s"
  failed+=("$1")
}

stream() {
  step step1_quickConnect
  step step2_findAndDetails
  start_sintel 10
  step step3_playAndSeek
  expect_progress "progress of a streamed film"
  # Servers that tell plays apart must not mix this one up with the first.
  start_sintel 10
  step step3_playAndSeek
  expect_progress "progress of the second play"
  start_sintel 10
  step step3_playWithMpv
  expect_progress "progress with mpv"
}

background() {
  local bunny films
  bunny=$(film_id Bunny)
  films="$sintel,$bunny"

  for method in quickReopening switchingFilms screenOff homeAndBack pictureInPicture closingMpv; do
    adb shell am force-stop "$APP"
    run_step BackgroundPlaybackJourneyTest "$method" -e films "$films" || failed+=("$method")
  done
  # The later steps count on Sintel being the only started film.
  set_position "$bunny" 0
}

downloaded() {
  start_sintel 10
  step step4_playDownloaded
  expect_progress "progress of a downloaded film"
  start_sintel 10
  server_down
  step step5_playOffline
  server_up
  step step6_backOnline
  expect_progress "progress made offline"
}

main() {
  sign_in
  server_up
  case $1 in
    stream) stream ;;
    background) background ;;
    downloaded) downloaded ;;
    *) return 2 ;;
  esac
  pull_screenshots "$2"
  if ((${#failed[@]})); then
    printf 'FAILED: %s\n' "${failed[@]}" >&2
    return 1
  fi
}

main "$@"
