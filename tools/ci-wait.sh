#!/usr/bin/env bash
# Wait until a PR's required checks (ci-ok, scope) finish. Exit: 0 passed, 1 failed, 2 gh error, 3 timeout.
# Uses `gh pr view`: `gh pr checks --json` needs a newer gh than Ubuntu ships.
set -euo pipefail
pr=${1:?usage: tools/ci-wait.sh <pr>}
for _ in $(seq 1 60); do
  # A check that has not reported yet is absent from the list, so it counts as pending.
  state=$(gh pr view "$pr" --json statusCheckRollup --jq '
    [.statusCheckRollup[] | select(.name == "ci-ok" or .name == "scope")]
    | if any(.[]; .conclusion == "FAILURE" or .conclusion == "CANCELLED" or .conclusion == "TIMED_OUT") then "fail"
      elif ([.[] | .name] | unique | length) == 2 and all(.[]; .conclusion == "SUCCESS") then "pass"
      else "pending" end') || exit 2
  case $state in
    pass) exit 0 ;;
    fail) echo "PR $pr: a required check failed" >&2; exit 1 ;;
  esac
  sleep 60
done
echo "PR $pr: required checks still pending after 60 minutes" >&2
exit 3
