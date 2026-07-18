# ROADMAP

Efor beklentisi **~2-3 tam gün**. Ödev açıkça diyor ki: *"Her şeyi mükemmel yapmaya
çalışmayın; neyi derinlemesine, neyi bilinçli olarak yüzeysel yaptığınızı
belgeleyin."* Bu yol haritası da ona göre kurgulandı — derinlik **F1, F5, F6, F7 +
Benim Eklemem** eksenlerinde, geri kalanı bilinçli olarak yeterli seviyede.

Sıralama ilkesi: **önce doğruluk çekirdeği, sonra dağıtık davranış, en son performans
ve cila.** Değerlendirme ağırlığı en yüksek şeyi en son bırakmıyorum.

Fazların iş kırılımı → [TASKS.md](TASKS.md) · Anlık blokerler → [TODO.md](TODO.md)

---

## Faz 0 — Ayağa kalkan iskelet *(~0.5 gün)*

**Amaç:** `docker-compose up` + tek komutla ayağa kalkan, testleri koşan bir taban.

- `pom.xml` onarımı (TODO B1 — repo şu an derlenmiyor)
- Eksik bağımlılıklar: NATS, ShedLock, Flyway, Testcontainers (TODO B2)
- `docker-compose.yml`: PostgreSQL + Redis + NATS
- Flyway ile şema + seed (50k sipariş / ~5 kalem)

**Çıkış kriteri:** Temiz makinede `docker compose up -d && ./mvnw spring-boot:run`
çalışıyor; `./mvnw test` yeşil.

> ⚠️ Bu faz bitmeden hiçbir şey doğrulanamaz. Koşullu atomic update ve partial unique
> index gibi kararların **tamamı** gerçek PostgreSQL'e bağlı — H2 üstünde bu tasarım
> test edilemez, dolayısıyla Testcontainers Faz 0'ın parçası, sonraya bırakılacak bir
> lüks değil.

---

## Faz 1 — Doğruluk çekirdeği: F1 + F2 *(~0.75 gün)*

**Amaç:** Sistemin üzerine kurulduğu iki iddia: stok doğruluğu ve genişletilebilir
fiyatlandırma.

- Alan modeli: `Product`, `Campaign`, `Stock`, `AppUser`, `Order`, `OrderItem`
- **F1:** koşullu atomic update (`WHERE remaining >= :q`) + affected-rows kontrolü (Karar 6)
- **F1 eşzamanlılık testi:** 100 thread son 10 stoğa saldırır — kova eksiye düşmez,
  başarılı sipariş sayısı = başlangıç stoğu, fazlası temiz reddedilir
- **F2:** `PricingRule` Strategy zinciri + `PricingContext`/`PricingResult` record'ları,
  üç kural, `@Order` sözleşmesi (Karar 5, 5a–5c)
- **F2 OCP testi:** `newRule_addsWithoutModifyingService`
- Fiyat snapshot'ı `OrderItem`'a (Karar 4)

**Çıkış kriteri:** Eşzamanlılık testi ve OCP testi yeşil. Bu ikisi ödevin en somut
kanıt talebi.

---

## Faz 2 — Dağıtık davranış: F5 + F6 *(~0.75 gün)*

**Amaç:** Çok-pod'da tutarlılık ve koordinasyon — ödevin gerçek zorluk ekseni.

- **F5:** `outbox` tablosu, sipariş ile **aynı transaction**'da insert; polling relay;
  kararlı `event_id`; `processed_events` ile dedup yapan basit consumer (Karar 8)
- **F5 testi:** NATS erişilemezken olay kaybolmaz; duplicate olay fark edilip loglanır
- **F6:** ShedLock (JDBC provider) + **idempotent koşullu iptal**
  (`WHERE status='RESERVED'`) → yalnızca 1 satır etkilendiyse stok iade (Karar 9)
- **F6 testi:** iki pod aynı siparişi işlese bile stok iki kez iade edilmez

**Çıkış kriteri:** Doğruluk koordinasyona değil DB kısıtına yaslanıyor ve bu testle
gösteriliyor. ShedLock **best-effort**; ikinci savunma katmanı olmadan F6 doğru değil.

---

## Faz 3 — Benim eklemem: F7 + dayanıklı rapor job'ı *(~0.75 gün)*

**Amaç:** Savunma seansında **en çok konuşulacak bölüm** (ödevin kendi ifadesi). Efor
buraya bilinçli olarak yığılıyor.

- **F7 hesaplama:** virtual thread fan-out + `exceptionally` ile per-item hata
  izolasyonu + per-item timeout; gerçek paralellik sınırı connection pool /
  semaphore ile hizalı (Karar 10)
- **F7 yürütme modeli (Karar 11):**
  - (a) `POST /admin/reports` → **202 Accepted + reportId**; `GET /admin/reports/{id}`
        ile ilerleme (polling)
  - (b) **Resumable:** `report_item` üzerinde `(report_id, product_id)` unique + upsert;
        `heartbeat_at` + ShedLock'lu reaper ile stale job devralma
  - (c) **Tetikleme:** partial unique index ile "günde 1" (race'e kapalı) + versiyonlu
        invalidate (silme değil, `SUPERSEDED`)
- **F7 testleri:** 10sn bütçesi; bir adım patladığında rapor kısmi sonuçla ayakta kalır

**Çıkış kriteri:** Rapor <10sn; bir ürün patladığında "480 ok / 20 fail" görünür;
pod ölürse iş kaldığı yerden devralınır.

> Buradaki değer canlı progress bar değil — **job'ın dağıtık dayanıklılığı.** Bunu
> anlatabilmek, kodun kendisinden daha önemli.

---

## Faz 4 — Okuma yolları: F3 + F4 *(~0.5 gün)*

**Amaç:** İkinci yük profili — çok okunan, nadiren değişen veri.

- **F3:** N+1'i kır (fetch join / `@EntityGraph` / projeksiyon) + **sorgu sayısını
  assert eden test** + seed veri üstünde p95 ölçümü
  - ⚠️ Önce kararı yaz (TODO B4) — DECISIONS'ta F3 için henüz karar yok
- **F4:** Redis cache + stok sıfırlanınca invalidasyon + kısa TTL → "tükendi" ≤5sn
  (Karar 7)
- **F4 testi:** stok bitince vitrin 5sn içinde "tükendi" gösterir

**Çıkış kriteri:** F3'ün sorgu sayısı sipariş sayısından bağımsız olduğu **testle**
gösteriliyor; F4'ün 5sn kısıtı karşılanıyor.

---

## Faz 5 — Segmentasyon (Karar 12) *(~0.25 gün, opsiyonel derinlik)*

- `user_metrics` senkron artımlı güncelleme (sipariş transaction'ı içinde)
- `user_assigned_segment` + `user_segment`
- Gece batch (ShedLock — koordinasyon aracını tekrar icat etme, Karar 9'u kullan)
- `FIRST_TIME_BUYER` senkron istisnası — yanlış-indirim penceresi açmamak için

> **Kapsam uyarısı:** Karar 12 tek başına ödevin gerektirdiğinden büyük. Zaman
> sıkışırsa segment kümesini daraltmak (ör. sadece `PREMIUM` + `FIRST_TIME_BUYER`)
> ve gerisini LIMITATIONS'a taşımak, yarım bırakmaktan iyidir. F2'nin kanıtı kural
> **mimarisi**, kural sayısı değil.

---

## Faz 6 — Teslim *(~0.25 gün)*

- `DECISIONS.md` / `AI-USAGE.md` / `LIMITATIONS.md` repo köküne taşındı, güncel
- `AI-USAGE.md` placeholder'ları dolduruldu (TODO B5)
- Commit geçmişi düşünce sürecini yansıtıyor
- Temiz makinede `docker compose up` + tek komut doğrulandı
- README'deki "Durum" uyarısı kaldırıldı

---

## Bilinçli olarak yapılmayacaklar

LIMITATIONS.md'de gerekçeleriyle duruyor — yol haritasına **girmiyorlar**, çünkü
kapsam dışı olmaları bir karar:

genel envanter yönetimi · CDC/Debezium · SSE/WebSocket canlı push · ayrı consumer
servisi · çok-ürünlü kampanya · batch-bazlı maliyet · JWT/auth katmanı · fiyat denetim
izi · kural parametrelerinin externalize edilmesi · kural exclusivity

---

## Zaman sıkışırsa

Kesme sırası — sondan başa:

1. **Faz 5** (segmentasyon) → daralt, LIMITATIONS'a taşı
2. **Faz 4 / F4** → cache yerine kısa TTL, invalidasyonu LIMITATIONS'a
3. **Faz 4 / F3** → kesme; ölçülebilir bir bütçesi var, kanıtı kolay

**Faz 1, 2, 3 kesilmez.** Ödevin kanıt istediği (F1/F5/F7) ve en çok konuşacağını
söylediği (Benim eklemem) yerler orada. Yarım bir F7 job'ı, eksiksiz bir F3'ten
değerlidir.
