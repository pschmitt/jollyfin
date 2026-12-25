#!/usr/bin/env bash
# Starts the disposable Silo server and sets it up: the public test account of the Jellyfin
# fixture, its films, and a series made of copies of a trailer. Needs ci/jellyfin/fetch-media.sh
# to have run. Take it down with `docker compose -f ci/silo/docker-compose.yml down --volumes`.
set -euo pipefail

API=http://127.0.0.1:8090/api/v2
COMPAT=http://127.0.0.1:8096
JSON='Content-Type: application/json'

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
media="$here/../jellyfin/media"

add_series() {
  local season="$media/shows/Fixture Show (2010)/Season 01" number

  mkdir -p "$season"
  for number in 1 2 3; do
    cp "$media/movies/Sintel (2010)/Sintel (2010).mp4" \
      "$season/Fixture Show (2010) - S01E0$number.mp4"
  done
}

# Silo hands out subtitles only to those who are signed in, and a missing one can stop playback.
add_subtitle() {
  printf '1\n00:00:01,000 --> 00:00:50,000\nSubtitle from the server\n' \
    >"$media/movies/Sintel (2010)/Sintel (2010).en.srt"
}

wait_for_server() {
  for _ in $(seq 60); do
    curl -fsS -m 3 -o /dev/null "$COMPAT/System/Info/Public" 2>/dev/null && return
    sleep 3
  done
  echo "Silo did not start" >&2
  return 1
}

add_library() {
  curl -fsS -o /dev/null "$API/libraries" -H "$JSON" \
    -H "Authorization: Bearer $token" -H "X-Profile-Id: $profile" \
    -d "{\"name\": \"$1\", \"type\": \"$2\", \"paths\": [\"/mnt/media/$3\"], \"trickplay_enabled\": false}"
}

# Two films, a series and its three episodes.
wait_for_library() {
  local client='MediaBrowser Client="ci", Device="ci", DeviceId="ci", Version="1"'
  local compat_token count

  compat_token=$(curl -fsS "$COMPAT/Users/AuthenticateByName" -H "Authorization: $client" \
    -H "$JSON" -d '{"Username": "admin", "Pw": "adminpass123"}' | jq -r .AccessToken)
  for _ in $(seq 60); do
    count=$(curl -fsS -H "Authorization: $client, Token=\"$compat_token\"" \
      "$COMPAT/Items?recursive=true&includeItemTypes=Movie,Series,Episode" | jq '.Items | length')
    [[ $count == 6 ]] && return
    sleep 3
  done
  echo "Silo found $count of 6 titles" >&2
  return 1
}

main() {
  SILO_SECRET_KEY=$(head -c 48 /dev/urandom | base64 -w0)
  export SILO_SECRET_KEY

  add_series
  add_subtitle
  docker compose -f "$here/docker-compose.yml" up --detach
  wait_for_server

  curl -fsS -o /dev/null "$API/auth/setup" -H "$JSON" \
    -d '{"username": "admin", "email": "admin@example.test", "password": "adminpass123", "create_default_profile": true}'
  token=$(curl -fsS "$API/auth/login" -H "$JSON" \
    -d '{"username": "admin", "password": "adminpass123"}' |
    jq -r '.access_token // .token // .tokens.access_token')
  profile=$(curl -fsS "$API/profiles" -H "Authorization: Bearer $token" |
    jq -r '[.. | objects | select(has("name") and has("id"))][0].id')
  add_library Movies movies movies
  add_library Shows series shows
  wait_for_library
}

main "$@"
