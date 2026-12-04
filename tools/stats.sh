#!/usr/bin/env bash
# Prints APK download counts per release channel and the repository's 14-day traffic.
# The website has no analytics by design; these GitHub numbers are the only usage signal.
# Usage: tools/stats.sh [owner/repo]   (needs an authenticated `gh`; traffic needs push access)
set -euo pipefail
repo="${1:-AfshinJalili/Messages}"

echo "APK downloads (all time, from GitHub Releases)"
gh api --paginate "repos/$repo/releases" \
  --jq '.[] | [.tag_name, (.prerelease|tostring), .published_at[:10], ([.assets[] | select(.name|endswith(".apk")) | .download_count] | add // 0)] | @tsv' |
  awk -F'\t' '
    $2 == "false"         { stable += $4; if ($4 > 0) printf "  %-22s %s  %5d\n", $1, $3, $4; next }
    $1 ~ /nightly/        { nightly += $4; next }
                          { other += $4 }
    END {
      printf "  stable total   %6d\n  nightly total  %6d\n  PR builds      %6d\n  all            %6d\n", stable, nightly, other, stable + nightly + other
    }'

echo
echo "Repository traffic (last 14 days)"
gh api "repos/$repo/traffic/views" --jq '"  page views \(.count), unique visitors \(.uniques)"'
gh api "repos/$repo/traffic/clones" --jq '"  clones \(.count), unique cloners \(.uniques)"'
echo "  top referrers:"
gh api "repos/$repo/traffic/popular/referrers" --jq '.[] | "    \(.referrer)  \(.count) views, \(.uniques) unique"'
