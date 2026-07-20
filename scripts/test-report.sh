#!/bin/sh

set -u

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_root=$(CDPATH= cd -- "$script_dir/.." && pwd)
output_file=${1:-"$repo_root/test-results.md"}
maven_cmd=${MAVEN_CMD:-"$repo_root/mvnw"}
docker_api_version=${NABIZ_DOCKER_API_VERSION:-1.44}
run_performance=${NABIZ_RUN_PERFORMANCE:-true}

if [ ! -x "$maven_cmd" ]; then
  printf 'Maven executable bulunamadi veya calistirilabilir degil: %s\n' "$maven_cmd" >&2
  exit 2
fi

work_dir=$(mktemp -d "${TMPDIR:-/tmp}/nabiz-test-report.XXXXXX")
trap 'rm -rf "$work_dir"' EXIT HUP INT TERM

main_log="$work_dir/main-suite.log"
performance_log="$work_dir/performance-suite.log"
report_files="$work_dir/report-files.txt"
suite_rows="$work_dir/suite-rows.tsv"

started_at=$(date '+%Y-%m-%d %H:%M:%S %Z')
started_epoch=$(date '+%s')
branch=$(git -C "$repo_root" branch --show-current 2>/dev/null || printf 'bilinmiyor')
commit=$(git -C "$repo_root" rev-parse --short HEAD 2>/dev/null || printf 'bilinmiyor')
if [ -n "$(git -C "$repo_root" status --porcelain 2>/dev/null)" ]; then
  worktree_state="Degisiklik var"
else
  worktree_state="Temiz"
fi
java_version=$(java -version 2>&1 | sed -n '1p')
maven_version=$("$maven_cmd" -version 2>&1 | sed -n '1p')

printf 'Ana test paketi calistiriliyor...\n'
(cd "$repo_root" && "$maven_cmd" clean test "-Dapi.version=$docker_api_version") \
  >"$main_log" 2>&1
main_status=$?
tail -n 20 "$main_log"

performance_status=0
if [ "$run_performance" = "true" ]; then
  printf '\nF3 50k performans testi calistiriliyor...\n'
  (cd "$repo_root" && "$maven_cmd" -pl nabiz-app -am test \
    -Dnabiz.performance=true \
    "-Dapi.version=$docker_api_version" \
    -Dtest=OrderListingSeedPerformancePostgresTest \
    -Dsurefire.failIfNoSpecifiedTests=false) >"$performance_log" 2>&1
  performance_status=$?
  tail -n 20 "$performance_log"
else
  printf '\nF3 50k performans testi NABIZ_RUN_PERFORMANCE=false nedeniyle atlandi.\n'
  printf 'Performans testi calistirilmadi.\n' >"$performance_log"
fi

: >"$report_files"
for module in nabiz-pricing-engine nabiz-app nabiz-nats-consumer; do
  reports_dir="$repo_root/$module/target/surefire-reports"
  if [ -d "$reports_dir" ]; then
    find "$reports_dir" -type f -name 'TEST-*.xml' -print >>"$report_files"
  fi
done
sort -o "$report_files" "$report_files"

attribute() {
  key=$1
  line=$2
  printf '%s\n' "$line" | sed -n "s/.* $key=\"\([^\"]*\)\".*/\1/p"
}

requirement_for() {
  case "$1" in
    *OrderReservationConcurrencyPostgresTest) printf 'F1' ;;
    *OrderListingQueryCountPostgresTest|*OrderListingSeedPerformancePostgresTest) printf 'F3' ;;
    *OutboxRelayPostgresTest|*ProcessedEventStoreDedupPostgresTest) printf 'F5' ;;
    *ReportJobWorkerTest) printf 'F7' ;;
    *) printf '-' ;;
  esac
}

: >"$suite_rows"
while IFS= read -r report; do
  [ -n "$report" ] || continue
  suite_line=$(sed -n '/<testsuite /{p;q;}' "$report")
  [ -n "$suite_line" ] || continue

  suite_name=$(attribute name "$suite_line")
  tests=$(attribute tests "$suite_line")
  failures=$(attribute failures "$suite_line")
  errors=$(attribute errors "$suite_line")
  skipped=$(attribute skipped "$suite_line")
  duration=$(attribute time "$suite_line")
  requirement=$(requirement_for "$suite_name")

  tests=${tests:-0}
  failures=${failures:-0}
  errors=${errors:-0}
  skipped=${skipped:-0}
  duration=${duration:-0}

  if [ "$failures" -gt 0 ] || [ "$errors" -gt 0 ]; then
    result="FAIL"
  elif [ "$tests" -eq "$skipped" ] && [ "$tests" -gt 0 ]; then
    result="SKIP"
  else
    result="PASS"
  fi

  short_name=${suite_name##*.}
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$requirement" "$short_name" "$tests" "$failures" "$errors" "$skipped" "$duration" "$result" \
    >>"$suite_rows"
done <"$report_files"

totals=$(awk -F '\t' '
  { tests += $3; failures += $4; errors += $5; skipped += $6; duration += $7 }
  END { printf "%d %d %d %d %.3f", tests, failures, errors, skipped, duration }
' "$suite_rows")
set -- $totals
total_tests=$1
total_failures=$2
total_errors=$3
total_skipped=$4
total_duration=$5
total_passed=$((total_tests - total_failures - total_errors - total_skipped))

if [ "$main_status" -eq 0 ] && [ "$performance_status" -eq 0 ] \
    && [ "$total_failures" -eq 0 ] && [ "$total_errors" -eq 0 ]; then
  overall="✅ BAŞARILI"
  exit_status=0
else
  overall="❌ BAŞARISIZ"
  exit_status=1
fi

p95_result=$(sed -n 's/.*F3 seed benchmark: /F3 seed benchmark: /p' "$performance_log" | tail -n 1)
if [ -z "$p95_result" ]; then
  p95_result="Ölçüm üretilmedi"
fi

finished_at=$(date '+%Y-%m-%d %H:%M:%S %Z')
finished_epoch=$(date '+%s')
wall_seconds=$((finished_epoch - started_epoch))

mkdir -p "$(dirname -- "$output_file")"
{
  printf '# Nabız Test Raporu\n\n'
  printf '> **Sonuç: %s**\n\n' "$overall"
  printf '## Koşu bilgileri\n\n'
  printf '| Alan | Değer |\n'
  printf '|---|---|\n'
  printf '| Başlangıç | %s |\n' "$started_at"
  printf '| Bitiş | %s |\n' "$finished_at"
  printf '| Toplam duvar süresi | %ss |\n' "$wall_seconds"
  printf '| Branch | `%s` |\n' "$branch"
  printf '| Commit | `%s` |\n' "$commit"
  printf '| Çalışma ağacı | %s |\n' "$worktree_state"
  printf '| Java | `%s` |\n' "$java_version"
  printf '| Maven | `%s` |\n' "$maven_version"
  printf '| Testcontainers API | `%s` |\n\n' "$docker_api_version"

  printf '## Özet\n\n'
  printf '| Toplam | Geçen | Başarısız | Hata | Atlanan | Suite süresi |\n'
  printf '|---:|---:|---:|---:|---:|---:|\n'
  printf '| %s | %s | %s | %s | %s | %ss |\n\n' \
    "$total_tests" "$total_passed" "$total_failures" "$total_errors" "$total_skipped" "$total_duration"

  printf '## Gereksinim bazında sonuçlar\n\n'
  printf '| Gereksinim | Test sınıfı | Test | Fail | Error | Skip | Süre | Sonuç |\n'
  printf '|---|---|---:|---:|---:|---:|---:|---|\n'
  while IFS="$(printf '\t')" read -r requirement suite tests failures errors skipped duration result; do
    case "$result" in
      PASS) badge='✅ PASS' ;;
      FAIL) badge='❌ FAIL' ;;
      *) badge='⚪ SKIP' ;;
    esac
    printf '| %s | `%s` | %s | %s | %s | %s | %ss | %s |\n' \
      "$requirement" "$suite" "$tests" "$failures" "$errors" "$skipped" "$duration" "$badge"
  done <"$suite_rows"

  printf '\n## F3 performans sonucu\n\n'
  printf '%s\n' "- $p95_result"
  printf '%s\n\n' '- Kabul kriteri: **p95 < 200ms**'

  printf '## Çalıştırılan komutlar\n\n'
  printf '```sh\n'
  printf './mvnw clean test -Dapi.version=%s\n' "$docker_api_version"
  if [ "$run_performance" = "true" ]; then
    printf './mvnw -pl nabiz-app -am test -Dnabiz.performance=true -Dapi.version=%s -Dtest=OrderListingSeedPerformancePostgresTest -Dsurefire.failIfNoSpecifiedTests=false\n' "$docker_api_version"
  else
    printf '# F3 performans testi atlandı: NABIZ_RUN_PERFORMANCE=false\n'
  fi
  printf '```\n'

  if [ "$main_status" -ne 0 ] || [ "$performance_status" -ne 0 ]; then
    printf '\n## Hata özeti\n\n'
    if [ "$main_status" -ne 0 ]; then
      printf '### Ana test paketi — exit %s\n\n```text\n' "$main_status"
      tail -n 80 "$main_log"
      printf '```\n\n'
    fi
    if [ "$performance_status" -ne 0 ]; then
      printf '### F3 performans testi — exit %s\n\n```text\n' "$performance_status"
      tail -n 80 "$performance_log"
      printf '```\n'
    fi
  fi
} >"$output_file"

printf '\nMarkdown raporu olusturuldu: %s\n' "$output_file"
exit "$exit_status"
