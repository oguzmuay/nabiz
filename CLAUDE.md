# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Bu proje ne

"Nabız" — sınırlı stoklu ürünlerin kısa süreli kampanyalarla satıldığı bir
platformun çekirdek servisi. Java 21 + Spring Boot 3.5.x + PostgreSQL + Redis +
NATS, çok-pod (5 instance) varsayımıyla tasarlanmış.

**Bu bir mülakat ödevi.** Teslimden sonra 60-90 dakikalık bir savunma seansı var:

> *"Kodunuzun rastgele seçilen bölümlerini satır satır açıklamanız... Kodun her
> satırından sorumlusunuz — kim veya ne yazmış olursa olsun."*

Bu, buradaki çalışma biçimini tamamen belirler. Gereksinimlerin tamamı:
`springboot-odev-13.md`.

İki branch var: `main` mülakat/backend kapsamı (kanonik branch), `full-stack`
buna ek olarak `nabiz-ui` modülünü içerir. `nabiz-ui` dizini `main`'de derlemeye
dahil değildir (`pom.xml` modül listesinde yoktur).

## En önemli kural: açıklanamayan kod = değersiz kod

Oğuz savunma seansında her satırı **kendi sözleriyle** savunmak zorunda. Bu yüzden:

- **Büyük kod blokları üretme.** Bir seferde bir kavram; küçük, gözden
  geçirilebilir adımlar.
- **Gerekçesiz seçim yapma.** Bir sınıf, bağımlılık, index ya da anotasyon
  ekliyorsan neden onu seçtiğini ve neyi elediğini söyle. "Yaygın olduğu için"
  ödevde açıkça geçersiz sayılan bir gerekçe.
- **Sessizce karar verme.** Tasarım kararı gerektiren bir yere geldiysen dur ve
  sor. Kararı Oğuz verir; senin işin alternatifleri görünür kılmak.
- **Emin değilsen söyle.** Doğrulanmamış şeyi doğrulanmış gibi sunma.

AI kullanıldığında `Teslimat/AI-USAGE.md` güncellenmeli — özellikle
**reddedilen/düzeltilen** öneriler.

## Kararlar kod değil, doküman tarafından yönetilir

Teslim dokümanları `Teslimat/` dizinindedir:

- `Teslimat/DECISIONS.md` — tasarım kararları; bu projenin tek doğruluk kaynağı.
  Kod ile doküman çelişiyorsa **bu bir bug'dır** — hangisinin yanlış olduğunu sor.
- `Teslimat/LIMITATIONS.md` — bilinçli sınırlamalar ve kapsam dışı bırakılanlar.
- `Teslimat/AI-USAGE.md` — AI kullanım kaydı.

Bir kararı değiştirmek gerekiyorsa: önce DECISIONS'ta gerekçesiyle değiştir,
sonra kodu.

## Zaten reddedilmiş alternatifler — geri getirme

Aşağıdakiler gerekçesiyle elenmiş kararlar. Bir ajan "yardımcı olmak" adına
bunları geri önerirse, verilmiş bir kararı sessizce geri alır:

| Yapma | Çünkü |
| --- | --- |
| F1'e optimistic lock (`@Version` + retry) | Flash-sale'de son adetlerde çakışma ~%100 → retry fırtınası (Karar 1) |
| F1'e pessimistic lock (`SELECT FOR UPDATE`) | İki round-trip + hot row'da bekleme kuyruğu (Karar 1) |
| Ürüne genel/fiziksel stok eklemek | Bu servis envanteri sahiplenmiyor; yarışılan tek şey kampanya kovası (Karar 2, LIMITATIONS §1) |
| F2 için EAV / `ProductMetadata` tablosu | F2 *kuralın* eklenmesini istiyor, verinin şeklinin değişmesini değil (Karar 3) |
| F4 için local cache (Caffeine) | 5 pod'da tutarlı invalidasyon yapısal olarak imkânsız → 5sn kısıtı düşer (Karar 4) |
| Outbox için CDC/Debezium | Bu ölçekte polling yeterli; ciddi işletme yükü (Karar 5, LIMITATIONS §2) |
| F6 kilidini Redis'e taşımak ("Redis zaten var") | F6 doğruluğunu cache'in fault domain'ine bağlar (Karar 6) |
| F7'de `parallelStream()` | Ortak FJ pool; boyut I/O-bound iş için yanlış ve kontrol edilemez (Karar 7) |
| F7'de global try-catch | Hangi ürünün patladığını gizler; kısmi sonuç **görünür** olmalı (Karar 7) |
| Rapor ilerlemesi için SSE/WebSocket | Bilinçli kapsam dışı — multi-node pub/sub gerektirir (LIMITATIONS §3) |
| Kampanyayı çok-ürünlü yapmak | Tek serileşme noktası olan kova modelini dağıtır (LIMITATIONS §6) |

Bunlardan biri gerçekten gerekli hale geldiyse: **sor**, sessizce değiştirme.

## Yol gösteren ilke

**Eşzamanlılık altındaki doğruluğu uygulama koduna değil, veritabanı kısıtına
yasla.** Multi-pod'da "önce oku-kontrol et, sonra yaz" yarış koşuludur.

Bir kod önerirken kendine sor: *bu garanti iki pod aynı anda çalışırsa da tutar
mı?* Tutmuyorsa yanlış katmandasın.

```java
// ✅ doğruluk DB'de
UPDATE stock SET remaining = remaining - :q WHERE id = :id AND remaining >= :q
// affected rows == 0 → stok yetmedi

// ❌ yarış koşulu
if (stock.getRemaining() >= q) { stock.setRemaining(stock.getRemaining() - q); }
```

Koordinasyon (ShedLock) **best-effort**'tur ve tek savunma hattı olamaz. Her
koordinasyonlu işin altında idempotent/koşullu bir update olmalı. Aynı ilke dört
yerde belirir: F1 koşullu atomic update, F6 `ACTIVE → EXPIRED` idempotent geçiş,
F7 tetiklemede `report_date` partial unique index, F7 resumable yazımda
`(report_id, product_id)` upsert.

## Komutlar

```bash
# Altyapı + iki uygulama + idempotent seed (tek Compose projesi)
docker compose up -d --build

# Lokal Maven çalıştırması (backend: http://localhost:8080)
./mvnw -pl nabiz-app -am spring-boot:run

# Tüm reactor testleri (Testcontainers → Docker engine erişilebilir olmalı)
./mvnw test

# Tek test sınıfı
./mvnw -pl nabiz-app -am test -Dtest=OrderReservationConcurrencyPostgresTest

# Gereksinim bazında Markdown test raporu (test-results.md) + opt-in perf testi
./scripts/test-report.sh

# F3'ün 50.000 siparişlik performans testi (normal pakette bilinçli opt-in)
./mvnw -pl nabiz-app -am test \
  -Dnabiz.performance=true \
  -Dtest=OrderListingSeedPerformancePostgresTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## Mimari

Maven multi-module reactor (`main` branch'inde üç modül):

- **`nabiz-pricing-engine`** — JPA'dan tamamen bağımsız fiyatlandırma çekirdeği.
  Paketler: `engine` (condition/effect implementasyonları, `PricingEngine`,
  `PricingRuleCompiler`), `model` (`PricingContext`, `PricingLine`), `rule`
  (tipli spec'ler), `result`. `PricingCondition`/`PricingEffect`
  implementasyonları **JPA entity görmez**; yalnızca `PricingContext` record'unu
  okur. Yeni condition/effect eklemek servis kodunu değiştirmemeli (F2'nin
  genişleme iddiası).
- **`nabiz-app`** — REST API, iş akışları, persistence, cache, scheduled job'lar.
  Katmanlar: `controller` → `service` → `repository`; `model/entity` JPA,
  `model/dto` API modelleri. `scheduler` tetikleyicileri
  (`BasketExpirationScheduler`, `OutboxRelayScheduler`, `ReportJobScheduler`)
  ile ağır işi yapan `scheduler/worker` sınıfları ayrıdır. `adapter` pricing
  engine'i ve rapor zenginleştirmeyi uygulamaya bağlar, `store` rapor job/komut
  persistence'ı, `cache` Redis vitrin cache'i. `security`: `main` branch'inde
  auth yok — filter chain tüm isteklere `permitAll` uygular; `/api/admin` yol
  adı yalnızca operasyonun niteliğini belirtir.
- **`nabiz-nats-consumer`** — sipariş olayı consumer'ı: `OrderEventListener` +
  `ProcessedEventStore` ile kalıcı duplicate tespiti.

Uçtan uca akış: rezervasyon kampanya kovasında koşullu atomic update ile stok
düşer (F1); ödeme anında fiyat snapshot'ı alınır ve sipariş olayı **aynı
transaction'da** outbox'a yazılır (F5); `OutboxRelayScheduler` olayları NATS'e
relay eder, consumer dedup ile tüketir; süresi dolan rezervasyonları ShedLock
koordinasyonlu batch idempotent biçimde iptal edip stoğu iade eder (F6).

## Konvansiyonlar

- **Şema Flyway ile** (`nabiz-app/src/main/resources/db/migration/V1__initial_schema.sql`),
  `ddl-auto: validate`. Partial unique index, upsert ve `shedlock` tablosu JPA
  ile üretilemez; bu tasarımda şema birinci sınıf. Şema değişikliği = yeni
  migration, mevcut migration'a dokunma.
- **Testler gerçek PostgreSQL'e karşı** (Testcontainers, tek kurulum noktası
  `AbstractPostgresTest`; Docker yoksa testler patlamaz, skip olur). Koşullu
  update, partial unique index ve upsert davranışı H2'de doğrulanamaz —
  **H2'ye geçme**.
- **Java 21** — `pom.xml` ve Docker base image tutarlı biçimde 21'de; ödev
  "17+" diyor, 21 bilinçli tercih (F7 virtual threads).
- **Doküman dili Türkçe.** Yeni doküman ve karar metinlerini Türkçe yaz.

## Test bir kanıt aracıdır, bir tik kutusu değil

Ödev üç yerde **testle kanıt** istiyor: F1 (eşzamanlılık), F5 (tutarlılık), F7
(bütçe + hata izolasyonu). Bu testler geçmek için değil, **iddiayı ispatlamak**
için var:

- F1: 100 thread son 10 stoğa saldırır → kova eksiye düşmez, başarılı sipariş
  sayısı tam olarak başlangıç stoğu kadar
- F2: yeni condition/effect servisi değiştirmeden eklenir; admin publish'i
  deployment olmadan yeni sepete uygulanır
- F5: NATS erişilemezken olay kaybolmaz; duplicate fark edilir
- F7: <10sn; bir adım patlarsa rapor kısmi sonuçla ayakta kalır

Bir testi geçirmek için üretim kodundaki garantiyi gevşetme. Test kırmızıysa
cevap genelde koddadır.

## Commit'ler

Ödev tek bir "initial commit"i açıkça reddediyor: *"düşünce sürecinizi yansıtan
adımlar görmek istiyoruz."*

- Küçük, tek konulu commit'ler; mesaj **neden**i anlatsın, **ne**yi değil
- Bir karar uygulanıyorsa commit mesajında ilgili Karar numarasına referans ver
- İstenmedikçe commit/push yapma
