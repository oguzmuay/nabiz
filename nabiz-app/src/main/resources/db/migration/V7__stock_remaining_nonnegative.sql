-- Baseline #5: stok kovasi icin degismez invariant - remaining asla negatif olamaz.
-- F1'in kosullu update'i (Karar 6) zaten remaining'i eksiye dusurmez; bu CHECK onu
-- KOD YOLUNDAN BAGIMSIZ garanti eder: WHERE kosulunu unutan/yanlis yazan herhangi
-- bir gelecek yazim (naif UPDATE, F6 stok iadesi bug'i, elle mudahale) sessizce
-- oversell yapamaz - transaction abort olur. Kontrol akisi kosullu update'te,
-- ihlal-edilemez garanti burada (iki farkli is - bkz. DECISIONS Karar 6 notu).
--
-- Ayri migration: V1 baseline'i zaten uygulanmis olabilir; Flyway uygulanmis
-- migration'in checksum'ini korur, o yuzden V1'i duzenlemek yerine ALTER eklenir.
ALTER TABLE stock ADD CONSTRAINT stock_remaining_nonnegative CHECK (remaining >= 0);
