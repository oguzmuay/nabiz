#!/bin/sh

set -u

script_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_root=$(CDPATH= cd -- "$script_dir/.." && pwd)
base_url=${NABIZ_BASE_URL:-http://localhost:8080}
base_url=${base_url%/}
user_id=${NABIZ_USER_ID:-100001}
output_dir=${1:-"$repo_root/test-results"}
main_report_file="$output_dir/MAIN_REPORT.md"
api_report_file="$output_dir/API_REPORT.md"
maven_report_file="$output_dir/MAVEN_TEST_REPORT.md"
maven_report_script="$repo_root/scripts/test-report.sh"
connect_timeout=${NABIZ_CONNECT_TIMEOUT:-5}
request_timeout=${NABIZ_REQUEST_TIMEOUT:-30}
report_poll_attempts=${NABIZ_REPORT_POLL_ATTEMPTS:-30}
report_poll_interval=${NABIZ_REPORT_POLL_INTERVAL:-1}
expected_report_products=${NABIZ_EXPECT_REPORT_PRODUCTS:-500}
max_body_chars=${NABIZ_MAX_BODY_CHARS:-12000}

for command in curl jq mktemp awk sed git; do
  if ! command -v "$command" >/dev/null 2>&1; then
    printf 'Gerekli komut bulunamadi: %s\n' "$command" >&2
    exit 2
  fi
done

if [ -e "$output_dir" ] && [ ! -d "$output_dir" ]; then
  printf 'Rapor çıktı yolu bir klasör olmalı: %s\n' "$output_dir" >&2
  exit 2
fi
if [ ! -x "$maven_report_script" ]; then
  printf 'Maven rapor scripti bulunamadı veya çalıştırılabilir değil: %s\n' \
    "$maven_report_script" >&2
  exit 2
fi
mkdir -p "$output_dir"

case "$user_id:$expected_report_products" in
  *[!0-9:]*|:*|*:)
    printf 'NABIZ_USER_ID ve NABIZ_EXPECT_REPORT_PRODUCTS pozitif sayilar olmali: %s / %s\n' \
      "$user_id" "$expected_report_products" >&2
    exit 2
    ;;
esac

work_dir=$(mktemp -d "${TMPDIR:-/tmp}/nabiz-api-report.XXXXXX")
trap 'rm -rf "$work_dir"' EXIT HUP INT TERM

rows_file="$work_dir/rows.tsv"
details_file="$work_dir/details.md"
f7_metrics_file="$work_dir/f7-metrics.md"
: >"$rows_file"
: >"$details_file"
: >"$f7_metrics_file"

case_number=0
pass_count=0
fail_count=0
last_status=000
last_body="$work_dir/empty-body.json"
: >"$last_body"
stop_reason=''

markdown_value() {
  printf '%s' "$1" | sed 's/|/\\|/g'
}

status_is_expected() {
  actual=$1
  expected=$2
  old_ifs=$IFS
  IFS=','
  for candidate in $expected; do
    if [ "$actual" = "$candidate" ]; then
      IFS=$old_ifs
      return 0
    fi
  done
  IFS=$old_ifs
  return 1
}

append_limited_file() {
  source_file=$1
  if [ ! -s "$source_file" ]; then
    printf '(boş)\n'
    return
  fi

  source_size=$(wc -c <"$source_file" | tr -d ' ')
  if [ "$source_size" -le "$max_body_chars" ]; then
    sed 's/```/` ` `/g' "$source_file"
  else
    LC_ALL=C head -c "$max_body_chars" "$source_file" | sed 's/```/` ` `/g'
    printf '\n... (%s byte yanıt, ilk %s byte gösterildi)\n' "$source_size" "$max_body_chars"
  fi
}

run_case() {
  method=$1
  path=$2
  expected_statuses=$3
  scenario=$4
  expectation=$5
  request_body=${6-}
  jq_assertion=${7-}

  case_number=$((case_number + 1))
  case_dir="$work_dir/case-$case_number"
  mkdir -p "$case_dir"
  response_body="$case_dir/body"
  response_headers="$case_dir/headers"
  curl_error="$case_dir/curl-error"
  request_url="$base_url$path"

  if [ -n "$request_body" ]; then
    curl_result=$(curl --silent --show-error \
      --connect-timeout "$connect_timeout" --max-time "$request_timeout" \
      --request "$method" --url "$request_url" \
      --header 'Accept: application/json' --header 'Content-Type: application/json' \
      --data "$request_body" \
      --dump-header "$response_headers" --output "$response_body" \
      --write-out '%{http_code}\t%{time_total}' 2>"$curl_error")
    curl_status=$?
  else
    curl_result=$(curl --silent --show-error \
      --connect-timeout "$connect_timeout" --max-time "$request_timeout" \
      --request "$method" --url "$request_url" \
      --header 'Accept: application/json' \
      --dump-header "$response_headers" --output "$response_body" \
      --write-out '%{http_code}\t%{time_total}' 2>"$curl_error")
    curl_status=$?
  fi

  actual_status=$(printf '%s' "$curl_result" | awk -F '\t' '{print $1}')
  duration=$(printf '%s' "$curl_result" | awk -F '\t' '{print $2}')
  actual_status=${actual_status:-000}
  duration=${duration:-0}
  result=PASS
  result_detail="HTTP $actual_status"

  if [ "$curl_status" -ne 0 ]; then
    result=FAIL
    result_detail="curl exit $curl_status"
  elif ! status_is_expected "$actual_status" "$expected_statuses"; then
    result=FAIL
    result_detail="HTTP $actual_status (beklenen: $expected_statuses)"
  elif [ -n "$jq_assertion" ] && ! jq -e "$jq_assertion" "$response_body" >/dev/null 2>&1; then
    result=FAIL
    result_detail="JSON kanıt koşulu sağlanmadı"
  fi

  if [ "$result" = PASS ]; then
    pass_count=$((pass_count + 1))
    badge='✅ PASS'
  else
    fail_count=$((fail_count + 1))
    badge='❌ FAIL'
  fi

  safe_scenario=$(markdown_value "$scenario")
  safe_path=$(markdown_value "$path")
  safe_expected=$(markdown_value "$expected_statuses")
  safe_actual=$(markdown_value "$actual_status")
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$case_number" "$safe_scenario" "$method $safe_path" "$safe_expected" \
    "$safe_actual" "$duration" "$badge" >>"$rows_file"

  {
    printf '### %s. %s — %s\n\n' "$case_number" "$scenario" "$badge"
    printf -- '- İstek: `%s %s`\n' "$method" "$request_url"
    printf -- '- Beklenti: %s (HTTP `%s`)\n' "$expectation" "$expected_statuses"
    printf -- '- Gerçekleşen: %s, süre `%ss`\n\n' "$result_detail" "$duration"
    printf '**İstek gövdesi**\n\n```json\n'
    if [ -n "$request_body" ]; then
      printf '%s' "$request_body" | jq . 2>/dev/null || printf '%s\n' "$request_body"
    else
      printf '(yok)\n'
    fi
    printf '```\n\n**Yanıt başlıkları**\n\n```http\n'
    if [ -s "$response_headers" ]; then
      tr -d '\r' <"$response_headers" | sed -E 's/^([Ss]et-[Cc]ookie:).*/\1 [MASKELENDİ]/'
    else
      printf '(yok)\n'
    fi
    printf '```\n\n**Yanıt gövdesi**\n\n```json\n'
    if jq . "$response_body" >"$case_dir/pretty-body" 2>/dev/null; then
      append_limited_file "$case_dir/pretty-body"
    else
      append_limited_file "$response_body"
    fi
    if [ -s "$curl_error" ]; then
      printf '```\n\n**curl stderr**\n\n```text\n'
      append_limited_file "$curl_error"
    fi
    printf '```\n\n'
  } >>"$details_file"

  last_status=$actual_status
  last_body=$response_body
  [ "$result" = PASS ]
}

finish_report() {
  started_at=$1
  finished_at=$(date '+%Y-%m-%d %H:%M:%S %Z')
  branch=$(git -C "$repo_root" branch --show-current 2>/dev/null || printf 'bilinmiyor')
  commit=$(git -C "$repo_root" rev-parse --short HEAD 2>/dev/null || printf 'bilinmiyor')
  if [ "$fail_count" -eq 0 ] && [ -z "$stop_reason" ]; then
    overall='✅ BAŞARILI'
  else
    overall='❌ BAŞARISIZ'
  fi

  {
    printf '# Nabız API Senaryo Raporu\n\n'
    printf '> **Sonuç: %s** — %s başarılı, %s başarısız senaryo.\n\n' \
      "$overall" "$pass_count" "$fail_count"
    printf '## Koşu bilgileri\n\n'
    printf '| Alan | Değer |\n|---|---|\n'
    printf '| Başlangıç | %s |\n' "$started_at"
    printf '| Bitiş | %s |\n' "$finished_at"
    printf '| Base URL | `%s` |\n' "$base_url"
    printf '| Test kullanıcısı | `%s` |\n' "$user_id"
    printf '| Beklenen F7 ürün sayısı | `%s` |\n' "$expected_report_products"
    printf '| Branch / commit | `%s` / `%s` |\n\n' "$branch" "$commit"
    printf '> Bu koşu yazma yapan API’leri gerçekten çağırır: stoktan bir adet ayırır, ödeme ile sipariş oluşturur, günlük raporu tetikler ve fiyat kural seti yaşam döngüsünü çalıştırır.\n\n'
    if [ -n "$stop_reason" ]; then
      printf '## Koşuyu durduran neden\n\n%s\n\n' "$stop_reason"
    fi
    printf '## Özet\n\n'
    printf '| # | Senaryo | Endpoint | Beklenen HTTP | Gerçek HTTP | Süre | Sonuç |\n'
    printf '|---:|---|---|---|---|---:|---|\n'
    while IFS="$(printf '\t')" read -r number scenario endpoint expected actual duration result; do
      printf '| %s | %s | `%s` | `%s` | `%s` | %ss | %s |\n' \
        "$number" "$scenario" "$endpoint" "$expected" "$actual" "$duration" "$result"
    done <"$rows_file"
    if [ -s "$f7_metrics_file" ]; then
      printf '\n'
      cat "$f7_metrics_file"
    fi
    printf '\n## İstek ve yanıt kanıtları\n\n'
    cat "$details_file"
    printf '## Yorumlama notları\n\n'
    printf '%s\n' '- `PASS`, HTTP durumunun ve varsa JSON kanıt koşulunun beklentiyle uyuştuğunu gösterir.'
    printf '%s\n' "- Büyük yanıtlar raporu okunabilir tutmak için $max_body_chars byte ile sınırlandırılır; kesme bilgisi kanıt bloğunda görünür."
    printf '%s\n' '- Asenkron rapor tamamlanana kadar yapılandırılmış sayıda sorgulanır; zaman aşımı API hatası değil senaryo hatası olarak görünür.'
  } >"$api_report_file"

  printf '\nMarkdown API raporu oluşturuldu: %s\n' "$api_report_file"
  [ "$overall" = '✅ BAŞARILI' ]
}

run_api_suite() {
  started_at=$(date '+%Y-%m-%d %H:%M:%S %Z')
  printf 'Nabız API senaryoları çalıştırılıyor: %s\n' "$base_url"
  printf 'Uyarı: Bu script sipariş, rapor ve fiyat kural seti verisi oluşturur.\n\n'

  run_case GET '/api/admin/pricing/catalog' '200' \
    'Fiyatlandırma kataloğunu oku' \
    'Ürün ve koşul katalogları dolu olmalı' '' \
    '.products | type == "array" and length > 0' || true
  catalog_body=$last_body
  product_id=$(jq -r '.products[0].value // empty' "$catalog_body" 2>/dev/null)

  run_case GET '/api/admin/pricing/rule-sets' '200' \
    'Fiyatlandırma çalışma alanını oku' \
    'Aktif set ve taslak bilgisi okunabilmeli' '' \
    'has("active") and has("draft")' || true
  workspace_body=$last_body

  if [ "$last_status" != 200 ] || [ -z "$product_id" ]; then
    stop_reason='Fiyatlandırma ön kontrolü tamamlanamadığı için yazma senaryoları başlatılmadı.'
    finish_report "$started_at"
    return $?
  fi
  existing_draft=$(jq -r '.draft.id // empty' "$workspace_body")
  if [ -n "$existing_draft" ]; then
    stop_reason="Önceden açık DRAFT kural seti bulundu (id=$existing_draft). Kullanıcı çalışmasını değiştirmemek için mutasyon başlamadan duruldu; taslağı yayınlayın/iptal edin ve scripti yeniden çalıştırın."
    finish_report "$started_at"
    return $?
  fi

  run_case GET '/campaigns/active' '200' \
    'Aktif kampanya vitrini' \
    'Stoklu ve aktif en az bir kampanya bulunmalı' '' \
    '.campaigns | any(.active == true and .remainingStock > 0)' || true
  campaigns_body=$last_body
  campaign_id=$(jq -r '.campaigns[] | select(.active == true and .remainingStock > 0) | .id' \
    "$campaigns_body" 2>/dev/null | head -n 1)
  if [ -z "$campaign_id" ]; then
    stop_reason='Rezerve edilebilir aktif kampanya bulunamadığı için sepet senaryosu çalıştırılamadı.'
    finish_report "$started_at"
    return $?
  fi

  orders_path="/orders?customerId=$user_id"
  run_case GET "$orders_path" '200' \
    'Siparişlerin başlangıç görüntüsü' \
    'Sipariş yanıtı JSON dizi olmalı' '' 'type == "array"' || true
  orders_before=$(jq 'length' "$last_body" 2>/dev/null || printf '0')

  basket_path="/basket?userId=$user_id"
  run_case GET "$basket_path" '200,204' \
    'Sepetin başlangıç görüntüsü' \
    'Mevcut teklif varsa 200, yoksa 204 dönmeli' || true

  reserve_path="/basket/reserve?userId=$user_id&campaignId=$campaign_id"
  run_case POST "$reserve_path" '200' \
    'Aktif kampanyadan stok ayır' \
    'Bir adet stok ayrılmalı' '' '.message | type == "string"' || true

  run_case GET "$basket_path" '200' \
    'Rezervasyon sonrası fiyat kanıtı' \
    'Güncel teklif en az bir sepet satırı içermeli' '' \
    '.lines | type == "array" and length > 0' || true

  pay_path="/basket/pay?userId=$user_id"
  run_case POST "$pay_path" '200' \
    'Sepeti öde' \
    'Rezervasyon PAID siparişe dönüşmeli' '' '.message | type == "string"' || true

  expected_order_count=$((orders_before + 1))
  run_case GET "$orders_path" '200' \
    'Ödeme sonrası sipariş kanıtı' \
    "Sipariş sayısı en az $expected_order_count olmalı" '' \
    "type == \"array\" and length >= $expected_order_count" || true

  run_case POST "/basket/reserve?userId=$user_id&campaignId=9223372036854775807" '404' \
    'Olmayan kampanyayı reddet' \
    'Negatif senaryo 404 dönmeli' '' '.message | type == "string"' || true

  run_case POST '/api/admin/reports' '200,202' \
    'Bugünün raporunu talep et' \
    'Yeni/çalışan rapor 202, tamamlanmış rapor 200 dönmeli' '' \
    '.id | type == "number"' || true
  report_id=$(jq -r '.id // empty' "$last_body" 2>/dev/null)
  if [ -n "$report_id" ]; then
    poll=1
    while [ "$poll" -le "$report_poll_attempts" ]; do
      run_case GET "/api/admin/reports/$report_id" '200' \
        "Rapor durumunu oku ($poll/$report_poll_attempts)" \
        'Rapor ve kalem sonuçları okunabilmeli' '' \
        '.report.id | type == "number"' || true
      report_status=$(jq -r '.report.status // empty' "$last_body" 2>/dev/null)
      case "$report_status" in
        COMPLETED) break ;;
        FAILED)
          fail_count=$((fail_count + 1))
          stop_reason="Günlük rapor FAILED durumuna geçti (id=$report_id)."
          break
          ;;
      esac
      poll=$((poll + 1))
      [ "$poll" -le "$report_poll_attempts" ] && sleep "$report_poll_interval"
    done
    if [ "${report_status:-}" != COMPLETED ] && [ "${report_status:-}" != FAILED ]; then
      fail_count=$((fail_count + 1))
      stop_reason="Günlük rapor $report_poll_attempts sorguda tamamlanmadı (son durum: ${report_status:-bilinmiyor})."
    fi
    if [ "${report_status:-}" = COMPLETED ]; then
      report_assertion="
        .report.status == \"COMPLETED\"
        and .report.totalCount == $expected_report_products
        and .report.processedCount == $expected_report_products
        and (.items | length) == $expected_report_products
        and all(.items[]; .status == \"SUCCESS\" or .status == \"FAILED\" or .status == \"TIMEOUT\")
        and ((.report.createdAt | sub(\"\\\\.[0-9]+Z$\"; \"Z\") | fromdateiso8601) as \$started
          | (.report.completedAt | sub(\"\\\\.[0-9]+Z$\"; \"Z\") | fromdateiso8601) as \$completed
          | (\$completed - \$started) < 10)
      "
      run_case GET "/api/admin/reports/$report_id" '200' \
        'F7 — 500 ürün ve 10 saniye bütçesi' \
        "$expected_report_products ürünün tamamı işlenmeli, kalemleri görünmeli ve rapor 10 saniyeden kısa sürmeli" '' \
        "$report_assertion" || true

      f7_duration=$(jq -r '
        def epoch_with_fraction:
          . as $value
          | ($value | sub("\\.[0-9]+Z$"; "Z") | fromdateiso8601)
            + (try ($value | capture("\\.(?<fraction>[0-9]+)Z$").fraction | ("0." + .) | tonumber) catch 0);
        (.report.completedAt | epoch_with_fraction) - (.report.createdAt | epoch_with_fraction)
      ' "$last_body" 2>/dev/null)
      f7_processed=$(jq -r '.report.processedCount' "$last_body")
      f7_total=$(jq -r '.report.totalCount' "$last_body")
      f7_items=$(jq -r '.items | length' "$last_body")
      f7_success=$(jq -r '[.items[] | select(.status == "SUCCESS")] | length' "$last_body")
      f7_failed=$(jq -r '[.items[] | select(.status == "FAILED")] | length' "$last_body")
      f7_timeout=$(jq -r '[.items[] | select(.status == "TIMEOUT")] | length' "$last_body")
      if awk -v duration="$f7_duration" 'BEGIN { exit !(duration < 10) }'; then
        f7_budget='✅ PASS'
      else
        f7_budget='❌ FAIL'
      fi
      {
        printf '## F7 ölçümü\n\n'
        printf '| Ölçüm | Değer |\n|---|---:|\n'
        printf '| İşlenen / toplam ürün | %s / %s |\n' "$f7_processed" "$f7_total"
        printf '| Dönen rapor kalemi | %s |\n' "$f7_items"
        printf '| SUCCESS / FAILED / TIMEOUT | %s / %s / %s |\n' \
          "$f7_success" "$f7_failed" "$f7_timeout"
        printf '| Oluşturulma süresi | %.3f saniye |\n' "$f7_duration"
        printf '| `< 10 saniye` bütçesi | %s |\n' "$f7_budget"
      } >"$f7_metrics_file"
    fi
  fi

  run_case POST '/api/admin/pricing/rule-sets/drafts' '201' \
    'Silinebilir taslak oluştur' \
    'Yeni DRAFT kural seti oluşturulmalı' '' '.status == "DRAFT"' || true
  disposable_draft_id=$(jq -r '.id // empty' "$last_body" 2>/dev/null)
  if [ -n "$disposable_draft_id" ]; then
    run_case GET "/api/admin/pricing/rule-sets/$disposable_draft_id" '200' \
      'Taslağı kimliğiyle oku' \
      'Oluşturulan taslak aynı kimlikle okunmalı' '' \
      ".id == $disposable_draft_id and .status == \"DRAFT\"" || true

    run_case POST '/api/admin/pricing/rule-sets/drafts' '409' \
      'İkinci açık taslağı reddet' \
      'Tek DRAFT kısıtı 409 üretmeli' '' '.message | type == "string"' || true

    invalid_rule='{"name":"","effectType":"PERCENTAGE_DISCOUNT","effectValue":101,"conditions":[]}'
    run_case POST "/api/admin/pricing/rule-sets/$disposable_draft_id/rules" '422' \
      'Geçersiz fiyat kuralını reddet' \
      'Alan doğrulama sorunları 422 üretmeli' "$invalid_rule" \
      '.validation | type == "array" and length > 0' || true

    run_case DELETE "/api/admin/pricing/rule-sets/$disposable_draft_id" '204' \
      'Taslağı iptal et' \
      'DRAFT silinmeli' || true
  fi

  run_case POST '/api/admin/pricing/rule-sets/drafts' '201' \
    'Yayınlanacak taslağı oluştur' \
    'Aktif setten kopyalanan veya boş DRAFT oluşmalı' '' '.status == "DRAFT"' || true
  draft_id=$(jq -r '.id // empty' "$last_body" 2>/dev/null)
  initial_rule_count=$(jq '.rules | length' "$last_body" 2>/dev/null || printf '0')

  if [ -n "$draft_id" ]; then
    rule_body=$(jq -cn --argjson product "$product_id" \
      '{name:"API kanıt no-op",effectType:"PERCENTAGE_DISCOUNT",effectValue:0,conditions:[{dimension:"PRODUCT",segment:null,category:null,campaignId:null,productId:$product}]}')

    if [ "$initial_rule_count" -eq 0 ]; then
      keeper_body=$(printf '%s' "$rule_body" | jq '.name = "API kanıt başlangıç no-op"')
      run_case POST "/api/admin/pricing/rule-sets/$draft_id/rules" '201' \
        'Boş set için etkisiz başlangıç kuralı ekle' \
        'Yayınlanabilir set en az bir kural taşımalı' "$keeper_body" \
        '.rules | length > 0' || true
    fi

    run_case POST "/api/admin/pricing/rule-sets/$draft_id/rules" '201' \
      'Fiyat kuralı ekle' \
      'Ürüne yüzde sıfır no-op kuralı eklenmeli' "$rule_body" \
      '.rules | length > 0' || true
    test_rule_id=$(jq -r '.rules[] | select(.name == "API kanıt no-op") | .id' "$last_body" | tail -n 1)
    rule_set_before_update=$last_body

    if [ -n "$test_rule_id" ]; then
      updated_rule_body=$(printf '%s' "$rule_body" | jq '.name = "API kanıt güncel no-op"')
      run_case PUT "/api/admin/pricing/rule-sets/$draft_id/rules/$test_rule_id" '200' \
        'Fiyat kuralını güncelle' \
        'Kural adı değişmeli, indirim yüzde sıfır kalmalı' "$updated_rule_body" \
        ".rules | any(.id == $test_rule_id and .name == \"API kanıt güncel no-op\")" || true

      if [ "$last_status" = 200 ]; then
        reorder_source=$last_body
      else
        # Güncelleme endpoint'i hata verdiyse transaction rollback olur. Son
        # başarılı taslak yanıtı reorder senaryosunun bağımsız devam etmesini sağlar.
        reorder_source=$rule_set_before_update
      fi
      phase=$(jq -r ".rules[] | select(.id == $test_rule_id) | .phase" "$reorder_source")
      phase_ids=$(jq -c --arg phase "$phase" '[.rules[] | select(.phase == $phase) | .id]' "$reorder_source")
      reorder_body=$(jq -cn --argjson ids "$phase_ids" '{ruleIds:$ids}')
      run_case PUT "/api/admin/pricing/rule-sets/$draft_id/phases/$phase/order" '200' \
        'Faz içi kural sırasını doğrula' \
        'Fazdaki bütün kimlikler bir kez kabul edilmeli' "$reorder_body" \
        '.validation.valid == true' || true

      run_case DELETE "/api/admin/pricing/rule-sets/$draft_id/rules/$test_rule_id" '200' \
        'Geçici fiyat kuralını sil' \
        'Geçici kural taslaktan kalkmalı' '' \
        ".rules | all(.id != $test_rule_id)" || true
    fi

    run_case POST "/api/admin/pricing/rule-sets/$draft_id/publish" '200' \
      'Fiyat kural setini yayınla' \
      'DRAFT atomik olarak ACTIVE olmalı' '' '.status == "ACTIVE"' || true
  fi

  finish_report "$started_at"
}

create_main_report() {
  run_started_at=$1
  run_finished_at=$(date '+%Y-%m-%d %H:%M:%S %Z')
  branch=$(git -C "$repo_root" branch --show-current 2>/dev/null || printf 'bilinmiyor')
  commit=$(git -C "$repo_root" rev-parse --short HEAD 2>/dev/null || printf 'bilinmiyor')

  if [ "$maven_status" -eq 0 ]; then
    maven_badge='✅ PASS'
  else
    maven_badge='❌ FAIL'
  fi
  if [ "$api_status" -eq 0 ]; then
    api_badge='✅ PASS'
  else
    api_badge='❌ FAIL'
  fi
  if [ "$maven_status" -eq 0 ] && [ "$api_status" -eq 0 ]; then
    overall='✅ BAŞARILI'
  else
    overall='❌ BAŞARISIZ'
  fi

  {
    printf '# Nabız Ana Test Raporu\n\n'
    printf '> **Sonuç: %s** — Maven: %s, API: %s.\n\n' \
      "$overall" "$maven_badge" "$api_badge"
    printf '## Koşu bilgileri\n\n'
    printf '| Alan | Değer |\n|---|---|\n'
    printf '| Başlangıç | %s |\n' "$run_started_at"
    printf '| Bitiş | %s |\n' "$run_finished_at"
    printf '| Branch / commit | `%s` / `%s` |\n' "$branch" "$commit"
    printf '| API hedefi | `%s` |\n\n' "$base_url"

    printf '## Test grupları\n\n'
    printf '| Test grubu | Sonuç | Ayrıntılı rapor |\n|---|---|---|\n'
    printf '| Maven birim, entegrasyon ve performans testleri | %s | [MAVEN_TEST_REPORT.md](./MAVEN_TEST_REPORT.md) |\n' "$maven_badge"
    printf '| REST API senaryoları ve F7 kanıtı | %s | [API_REPORT.md](./API_REPORT.md) |\n\n' "$api_badge"

    printf '## Maven test sonuçları\n\n'
    printf 'Komutlar, ortam bilgileri, süreler ve hata çıktıları için [ayrıntılı Maven raporuna](./MAVEN_TEST_REPORT.md) bakın.\n\n'
    if [ -s "$maven_report_file" ]; then
      awk '
        /^## Gereksinim bazında sonuçlar$/ { section = 1; next }
        section && /^## / { exit }
        section && /^\|/ { print }
      ' "$maven_report_file"
    else
      printf '> Maven alt raporu üretilemedi.\n'
    fi

    printf '\n## API senaryo sonuçları\n\n'
    printf 'İstek ve yanıt gövdeleri, HTTP başlıkları ve doğrulama kanıtları için [ayrıntılı API raporuna](./API_REPORT.md) bakın.\n\n'
    printf '| # | Senaryo | Endpoint | Beklenen HTTP | Gerçek HTTP | Süre | Sonuç |\n'
    printf '|---:|---|---|---|---|---:|---|\n'
    while IFS="$(printf '\t')" read -r number scenario endpoint expected actual duration result; do
      printf '| %s | %s | `%s` | `%s` | `%s` | %ss | %s |\n' \
        "$number" "$scenario" "$endpoint" "$expected" "$actual" "$duration" "$result"
    done <"$rows_file"
    if [ -s "$f7_metrics_file" ]; then
      printf '\n'
      cat "$f7_metrics_file"
    fi
  } >"$main_report_file"

  printf '\nAna Markdown raporu oluşturuldu: %s\n' "$main_report_file"
}

main() {
  run_started_at=$(date '+%Y-%m-%d %H:%M:%S %Z')

  printf 'Maven testleri çalıştırılıyor...\n'
  "$maven_report_script" "$maven_report_file"
  maven_status=$?
  if [ ! -s "$maven_report_file" ]; then
    {
      printf '# Nabız Maven Test Raporu\n\n'
      printf '> **Sonuç: ❌ BAŞARISIZ** — test raporu üretilemedi (exit `%s`).\n' "$maven_status"
    } >"$maven_report_file"
  fi

  printf '\nAPI senaryolarına geçiliyor...\n'
  run_api_suite
  api_status=$?

  create_main_report "$run_started_at"

  if [ "$maven_status" -eq 0 ] && [ "$api_status" -eq 0 ]; then
    return 0
  fi
  return 1
}

main
