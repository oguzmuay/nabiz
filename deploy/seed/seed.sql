-- ============================================================================
-- Nabiz seed veri seti  (F3 perf butcesi + F4 vitrin + F7 gun sonu raporu icin)
-- ----------------------------------------------------------------------------
-- Bu dosya SEMA URETMEZ; sema Flyway'in tek V1 baseline'i, ddl-auto: validate. Burasi
-- yalnizca satir uretir. Idempotency ve "sema hazir mi" beklemesi
-- seed-entrypoint.sh'da; bu dosya saf INSERT, tek transaction'da calisir.
--
-- Tasarim:
--  * Kimlikler (product/campaign/stock/app_user/order) ACIK verilir ki
--    generate_series ile FK'ler deterministik baglansin. Sona setval ile
--    IDENTITY dizileri max(id)'ye cekilir; yoksa uygulamanin ilk insert'i
--    tohumlanmis id'lerle carpisir.
--  * order_item / user_metrics / user_assigned_segment kimlikleri
--    IDENTITY'ye birakilir (referans verilmiyor); dizileri kendiliginden ilerler.
--  * setseed: random() tekrarlanabilir olsun (perf testi ayni veriyle kossun).
--
-- Boyut:  500 urun/kampanya/stok · 5.000 kullanici · 50.000 siparis · ~5 kalem/sip.
--         Ilk 10.000 siparis BUGUNE tarihli (F7 "o gunun siparisleri").
-- ============================================================================

SELECT setseed(0.42);

-- --- 1) Urun katalogu -------------------------------------------------------
-- F7 raporu ~500 urun uzerinden doner; katalog tam 500. base_price referans
-- fiyat (kampanya fiyati bundan turer, Karar 13), cost F7 marji icin (~%60).
-- Kategori degerleri ProductCategory enum anahtarlaridir (Karar V8); entity
-- EnumType.STRING okudugu icin gecersiz metin runtime'da patlatir.
--
-- DIKKAT: base_price'i ureten random() bir CTE'nin SELECT listesinde, korelasyonsuz
-- bir LATERAL alt-sorguda DEGIL. Korelasyonsuz tek-satirlik LATERAL bir subplan'dir:
-- volatile deger bir kez hesaplanip her satira kopyalanir → 500 urun ayni fiyati alir.
-- MATERIALIZED: cizim satir basina bir kez yapilsin ki base_price ile cost (base*0.6)
-- ayni cekilise yaslansin; inline edilirse random() iki kez kosar, ikisi tutmaz.
WITH product_price AS MATERIALIZED (
    SELECT g, round((100 + random() * 900)::numeric, 4) AS base
    FROM generate_series(1, 500) g
)
INSERT INTO product (id, code, name, description, category, origin_country, seller_id, base_price, cost, active)
SELECT pp.g,
       'P' || lpad(pp.g::text, 5, '0'),
       'Urun ' || pp.g,
       'Seed urunu ' || pp.g,
       (ARRAY['ELECTRONICS','FASHION','HOME','COSMETICS','SPORTS'])[1 + (pp.g % 5)],
       (ARRAY['TR','DE','CN','US'])[1 + (pp.g % 4)],
       'SELLER-' || lpad((1 + (pp.g % 20))::text, 2, '0'),
       pp.base,
       round(pp.base * 0.6, 4),
       true
FROM product_price pp;

-- --- 2) Kampanyalar (urun basina bir kampanya) ------------------------------
-- Tip id%3 ile degisir; discount_value tipe gore anlam degistirir (yuzde /
-- sabit indirim / sabit fiyat). Zaman penceresi id%4 ile: aktif / gelecek /
-- gecmis — F4 vitrini "aktif olan"i secebilsin diye karisik.
INSERT INTO campaign (id, product_id, name, description, type, discount_value, starts_at, ends_at)
SELECT p.id, p.id,
       'Kampanya ' || p.id,
       'Seed kampanyasi ' || p.id,
       t.type,
       CASE t.type
         WHEN 'PERCENTAGE_DISCOUNT' THEN round((10 + (p.id % 50))::numeric, 4)   -- %10..%59
         WHEN 'FIXED_DISCOUNT'      THEN round((20 + (p.id % 80))::numeric, 4)   -- 20..99 TL indirim
         WHEN 'FIXED_PRICE'         THEN round((p.base_price * 0.4)::numeric, 4) -- base'in %40'i sabit fiyat
       END,
       w.starts_at, w.ends_at
FROM product p
CROSS JOIN LATERAL (SELECT (ARRAY['PERCENTAGE_DISCOUNT','FIXED_DISCOUNT','FIXED_PRICE'])[1 + (p.id % 3)] AS type) t
CROSS JOIN LATERAL (
  SELECT CASE (p.id % 4)
           WHEN 0 THEN now() - interval '1 hour'   -- aktif: basladi
           WHEN 1 THEN now() + interval '1 day'    -- gelecek
           ELSE       now() - interval '10 day'    -- gecmis
         END AS starts_at,
         CASE (p.id % 4)
           WHEN 0 THEN now() + interval '6 hour'   -- aktif: henuz bitmedi
           WHEN 1 THEN now() + interval '3 day'
           ELSE       now() - interval '2 day'
         END AS ends_at
) w;

-- --- 3) Stok kovalari (kampanya basina bir kova) ----------------------------
-- F1'de yarisilan hot row. Her 10 kampanyada biri 0 = "tukendi" (F4 vitrini
-- bunu 5sn icinde yansitmali). Digerleri 1..500 arasi.
INSERT INTO stock (id, campaign_id, remaining)
SELECT c.id, c.id,
       CASE WHEN c.id % 10 = 0 THEN 0 ELSE 1 + floor(random() * 500)::int END
FROM campaign c;

-- --- 4) Kullanicilar --------------------------------------------------------
-- 5.000 kullanici → 50.000 siparis ortalama ~10 siparis/kullanici; F3'un
-- GET /orders?userId= sorgusu bos donmesin, sayfalanacak kadar veri olsun.
-- Seed kullanicilarinin parolasi yoktur ve login olamamasi icin disabled'dir.
-- ID'ler demo user/admin ile carismamasi icin 100001'den baslar.
INSERT INTO app_user (id, username, name, email, password_hash, role, enabled)
SELECT 100000 + g,
       'seed-user-' || g,
       'Kullanici ' || g,
       'kullanici' || g || '@nabiz.test',
       '!SEED_USER_HAS_NO_PASSWORD!',
       'ROLE_USER',
       false
FROM generate_series(1, 5000) g;

-- --- 5) Siparisler ----------------------------------------------------------
-- Durum dagilimi ~%70 PAID, %20 CANCELLED, %10 RESERVED (10 elemanli dizi).
-- Ilk 10.000: bugun (gunun basi..simdi arasi rastgele saat) — F7 kapsami.
-- Kalan 40.000: son 90 gune yayilir.
INSERT INTO "order" (id, user_id, status, created_at, total_amount)
SELECT g,
       100001 + floor(random() * 5000)::int,
       (ARRAY['PAID','PAID','PAID','PAID','PAID','PAID','PAID','CANCELLED','CANCELLED','RESERVED'])[1 + floor(random() * 10)::int],
       CASE WHEN g <= 10000
            THEN date_trunc('day', now()) + (random() * (now() - date_trunc('day', now())))
            ELSE now() - (interval '1 day' * (1 + floor(random() * 89)))
       END,
       0
FROM generate_series(1, 50000) g;

-- --- 6) Siparis kalemleri (siparis basina 3..7 kalem, ort. ~5) --------------
-- Her kalem rastgele bir kampanyaya isaret eder; urun o kampanyanin urunudur.
-- Fiyat snapshot'i (Karar 4/13) satis anini dondurur: base_price, cozulmus
-- campaign_price ve kampanya tanimi kaleme yazilir. Seed'de F2 (segment/sepet)
-- ek indirimi UYGULANMAZ → unit_price = campaign_price (dogru ve yalin: tarihi
-- satirlar icin ek kural varsaymiyoruz).
--
-- kampanya/adet cekilisi burada da bir CTE'nin SELECT listesinde (satir basina),
-- korelasyonsuz LATERAL'da DEGIL — yoksa tek kampanya tum kalemlere kopyalanir ve
-- F3/F7 dagilimi coker. MATERIALIZED: cid/quantity satir basina bir kez sabitlensin.
WITH item_line AS MATERIALIZED (
    SELECT o.id                                AS order_id,
           1 + floor(random() * 500)::int      AS cid,
           1 + floor(random() * 3)::int        AS quantity
    FROM "order" o
    CROSS JOIN LATERAL generate_series(1, 3 + (o.id % 5)) AS gi(n)
)
INSERT INTO order_item (order_id, product_id, campaign_id, quantity, unit_price, base_price, campaign_price, campaign_name, campaign_type, discount_value)
SELECT il.order_id, p.id, c.id, il.quantity,
       cp.price, p.base_price, cp.price, c.name, c.type, c.discount_value
FROM item_line il
JOIN campaign c ON c.id = il.cid
JOIN product  p ON p.id = c.product_id
CROSS JOIN LATERAL (
  SELECT CASE c.type
           WHEN 'PERCENTAGE_DISCOUNT' THEN round(p.base_price * (1 - c.discount_value / 100), 4)
           WHEN 'FIXED_DISCOUNT'      THEN greatest(round(p.base_price - c.discount_value, 4), 0)
           WHEN 'FIXED_PRICE'         THEN c.discount_value
         END AS price
) cp;

-- V17 ile zorunlu olan siparis snapshot toplami, kalemler olustuktan sonra
-- ayni seed transaction'i icinde hesaplanir.
UPDATE "order" o
SET total_amount = totals.amount
FROM (
    SELECT order_id, SUM(unit_price * quantity) AS amount
    FROM order_item
    GROUP BY order_id
) totals
WHERE totals.order_id = o.id;

-- --- 7) Kullanici metrikleri (siparislerden turetilir) ----------------------
-- 1-1 app_user. total_orders/total_spent yalniz PAID uzerinden; window/preferred
-- alanlari gece batch'in isi (Karar 12) — seed onlari uydurmaz, NULL birakir.
INSERT INTO user_metrics (user_id, total_orders, total_spent, window_spent, preferred_category, last_computed_at)
SELECT u.id,
       count(DISTINCT o.id),
       coalesce(sum(oi.unit_price * oi.quantity), 0),
       NULL, NULL, NULL
FROM app_user u
LEFT JOIN "order"    o  ON o.user_id = u.id AND o.status = 'PAID'
LEFT JOIN order_item oi ON oi.order_id = o.id
WHERE u.id BETWEEN 100001 AND 105000
GROUP BY u.id;

-- --- 8) Elle atanmis segmentler (F2 kurallarini uyarabilmek icin) -----------
-- Turetilmis segment tablosu (user_segment) BILINCLI bos: onu gece batch
-- uretir (Karar 12), seed sahtesini yazmaz. Yalniz elle atamalar tohumlanir.
INSERT INTO user_assigned_segment (user_id, segment)
SELECT id, 'PREMIUM' FROM app_user WHERE id BETWEEN 100001 AND 105000 AND id % 10 = 0;
INSERT INTO user_assigned_segment (user_id, segment)
SELECT id, 'CORPORATE' FROM app_user WHERE id BETWEEN 100001 AND 105000 AND id % 25 = 0;

-- --- 9) IDENTITY dizilerini acik id'lerin ustune cek --------------------------
-- Acik id verdigimiz tablolarda dizi ilerlemedi; app'in ilk insert'i carpismasin.
SELECT setval(pg_get_serial_sequence('product',   'id'), (SELECT max(id) FROM product));
SELECT setval(pg_get_serial_sequence('campaign',  'id'), (SELECT max(id) FROM campaign));
SELECT setval(pg_get_serial_sequence('stock',     'id'), (SELECT max(id) FROM stock));
SELECT setval(pg_get_serial_sequence('app_user',  'id'), (SELECT max(id) FROM app_user));
SELECT setval(pg_get_serial_sequence('"order"',   'id'), (SELECT max(id) FROM "order"));
