#!/bin/sh
# Nabiz seeder — tek atimlik. Sema Flyway'in (nabiz-app baslarken migrate eder),
# bu container onu OLUSTURMAZ, hazir olmasini BEKLER, sonra bir kez seed'ler.
#
# Neden depends_on yok: postgres ayri compose projesinde (infrastructure);
# cross-project depends_on kurulamaz. O yuzden dogruluk bir bekleme dongusune
# yaslanir — hem postgres'in ayaga kalkmasini hem Flyway'in bitmesini tolere eder.
set -eu

echo "[seed] sema bekleniyor (Flyway V1..V5)..."
# app_user en son versiyonlu migration (V5); varsa V1..V5 bitmis demektir.
# "order" reserved kelime, tirnaklanmak zorunda.
until [ "$(psql -tAc "SELECT to_regclass('public.app_user') IS NOT NULL AND to_regclass('public.\"order\"') IS NOT NULL" 2>/dev/null)" = "t" ]; do
  sleep 2
done

# Idempotency: veri varsa dokunma. `docker compose up` tekrar kosuldugunda
# 50k satiri ikinci kez basmasin (ve tohumlu id'ler UNIQUE'e carpmasin).
if [ "$(psql -tAc 'SELECT count(*) FROM "order"')" != "0" ]; then
  echo "[seed] veri zaten mevcut — atlaniyor."
  exit 0
fi

echo "[seed] seed.sql calistiriliyor (tek transaction)..."
# --single-transaction: hepsi-ya-hicbiri; ortada patlarsa yarim veri kalmaz.
psql --single-transaction -v ON_ERROR_STOP=1 -f /seed/seed.sql
echo "[seed] tamamlandi."
