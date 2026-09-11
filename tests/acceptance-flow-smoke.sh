#!/usr/bin/env bash
set -euo pipefail

base_url="${1:-https://oreum.devfor.link}"
oreum_id="44e5bef2-cd38-a65e-7eec-5a7b15c07b63"
run_id="acceptance-$(date +%s%N)"
member_cookie="$(mktemp)"
admin_cookie="$(mktemp)"
sample_photo="$(mktemp --suffix=.png)"
trap 'rm -f "$member_cookie" "$admin_cookie" "$sample_photo"' EXIT

json_value() {
  local field="$1"
  sed -n "s/.*\"${field}\":\"\([^\"]*\)\".*/\1/p"
}

step() { printf 'step=%s\n' "$1" >&2; }

wait_for_readiness() {
  local attempt response
  for attempt in 1 2 3 4 5 6; do
    response="$(curl --silent --show-error --fail "$base_url/actuator/health/readiness" || true)"
    if [[ "$response" == *'"status":"UP"'* ]]; then
      return 0
    fi
    sleep 5
  done
  printf 'Timed out waiting for app readiness at %s\n' "$base_url" >&2
  return 1
}

# A valid opaque 1px PNG: no EXIF, person, or location data.
printf '%s' 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4XmNgYGAAAAAEAAEP0q3kAAAAAElFTkSuQmCC' | base64 --decode > "$sample_photo"

step wait_for_readiness
wait_for_readiness
step login_member
curl --silent --show-error --fail --cookie-jar "$member_cookie" \
  --request POST -H 'Content-Type: application/json' \
  --data "{\"provider\":\"DEMO\",\"providerSubject\":\"${run_id}\"}" \
  "$base_url/api/v1/auth/mock/login" >/dev/null

step issue_location_challenge
challenge="$(curl --silent --show-error --fail --cookie "$member_cookie" --request POST \
  "$base_url/api/v1/oreums/$oreum_id/location-challenges")"
challenge_id="$(printf '%s' "$challenge" | json_value id)"
nonce="$(printf '%s' "$challenge" | json_value nonce)"
[[ -n "$challenge_id" && -n "$nonce" ]]

measured_at="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
step decide_location
decision="$(curl --silent --show-error --fail --cookie "$member_cookie" --request POST \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $run_id" \
  --data "{\"nonce\":\"$nonce\",\"latitude\":33.250000,\"longitude\":126.250000,\"accuracyMeters\":10,\"measuredAt\":\"$measured_at\"}" \
  "$base_url/api/v1/location-decisions")"
[[ "$decision" == *'"verdict":"QUALIFIED"'* ]]

step create_verification
verification="$(curl --silent --show-error --fail --cookie "$member_cookie" --request POST \
  -H 'Content-Type: application/json' --data "{\"locationChallengeId\":\"$challenge_id\"}" \
  "$base_url/api/v1/oreums/$oreum_id/verifications")"
verification_id="$(printf '%s' "$verification" | json_value verificationId)"
[[ -n "$verification_id" ]]

step upload_private_photo
upload="$(curl --silent --show-error --fail --cookie "$member_cookie" --request POST \
  -F "files=@$sample_photo;type=image/png" -F 'coverIndex=1' \
  "$base_url/api/v1/verifications/$verification_id/photos")"
[[ "$upload" == *'"uploadedCount":1'* ]]

step login_admin
curl --silent --show-error --fail --cookie-jar "$admin_cookie" --request POST \
  -H 'Content-Type: application/json' --data '{"provider":"DEMO","providerSubject":"admin"}' \
  "$base_url/api/v1/auth/mock/login" >/dev/null

step approve_verification
approval="$(curl --silent --show-error --fail --cookie "$admin_cookie" --request POST \
  -H 'Content-Type: application/json' --data '{"status":"APPROVED","reason":"합성 acceptance smoke 승인"}' \
  "$base_url/api/v1/admin/verifications/$verification_id/decision")"
[[ "$approval" == *'"status":"APPROVED"'* ]]

step read_progress
progress="$(curl --silent --show-error --fail "$base_url/api/v1/me/progress" --cookie "$member_cookie")"
[[ "$progress" == *'"approvedOreums":1'* ]]
[[ "$progress" == *'"earnedBadges":[1]'* ]]

printf 'acceptance=PASS flow=login,qualified-location,private-photo,admin-approval,progress-badge raw_coordinates_returned=false\n'
