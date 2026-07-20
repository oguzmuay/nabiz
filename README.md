# Nabız — Hızlı Satış Platformu

Sınırlı stoklu ürünlerin kısa süreli kampanyalarla satıldığı, çok
instance çalışacak bir Spring Boot backend çalışmasıdır. Gereksinimlerin
tamamı [`springboot-odev-13.md`](springboot-odev-13.md) dosyasında yer alır.

## Branch'ler

Repo iki farklı inceleme amacına göre ayrılmıştır:

| Branch | Amaç | İçerik |
| --- | --- | --- |
| `main` | Mülakat ve backend kod incelemesi | Ödevde istenen REST endpoint'leri, fiyat motoru, PostgreSQL/Redis/NATS entegrasyonları, scheduled job/worker'lar ve bunları kanıtlayan testler |
| `full-stack` | Uçtan uca demo ve UI incelemesi | `main` kapsamının tamamına ek olarak ayrı `nabiz-ui` Spring MVC/Thymeleaf modülü, statik dosyalar ve UI container'ı |

Mülakat için varsayılan ve kanonik branch `main`dir. UI, backend ödevinin
değerlendirme yüzeyini kalabalıklaştırmaması için yalnızca `full-stack`
branch'inde tutulur:

```bash
git switch main        # backend/mülakat kapsamı
git switch full-stack  # backend + web arayüzü
```

## Modüller

| Modül | Rol | Branch |
| --- | --- | --- |
| `nabiz-app` | REST API, iş akışları, persistence, cache ve scheduled job'lar | Her ikisi |
| `nabiz-pricing-engine` | JPA'dan bağımsız, genişletilebilir fiyatlandırma çekirdeği | Her ikisi |
| `nabiz-nats-consumer` | Sipariş olayı consumer'ı ve duplicate event tespiti | Her ikisi |
| `nabiz-ui` | Backend'i HTTP ile kullanan Spring MVC/Thymeleaf demo uygulaması | Yalnızca `full-stack` |

## Ödev kapsamı

| Beklenti | Uygulama |
| --- | --- |
| F1 — stok doğruluğu | `remaining >= quantity` koşullu atomik update; 100 thread/son 10 stok testi |
| F2 — genişletilebilir fiyatlandırma | Tipli condition/effect kataloğu, sürümlü kural setleri ve kalıcı sepet teklifi |
| F3 — sipariş listeleme | `GET /orders?customerId=...`; tek düz projeksiyon sorgusu, seed p95 ölçümü |
| F4 — kampanya vitrini | `GET /campaigns/active`; Redis cache, commit sonrası invalidasyon ve 5 saniye TTL |
| F5 — sipariş olayları | Transactional outbox, NATS relay ve consumer tarafında kalıcı dedup |
| F6 — rezervasyon zaman aşımı | ShedLock koordinasyonu, DB saatli ve idempotent batch expiration |
| F7 — gün sonu raporu | Admin rapor endpoint'leri, virtual-thread fan-out ve kalem bazlı hata izolasyonu |
| Ek çalışma | Asenkron/resumable rapor job'ı, heartbeat ve reaper |

Backend'deki scheduler'lar `BasketExpirationScheduler`, `OutboxRelayScheduler` ve
`ReportJobScheduler`; ağır işleri yürüten worker'lar ayrı sınıflardır. Bu
sınıflar ve testleri iki branch'te de aynıdır.

## HTTP API yüzeyi

`main` branch'inde kimlik doğrulama ve yetkilendirme yoktur. Spring Security
filter chain'i tüm isteklere `permitAll` uygular; HTTP Basic ve form login
kapalıdır. `/api/admin` yol adı yalnızca operasyonun niteliğini belirtir ve
login gerektirmez.

| Gereksinim | Endpoint |
| --- | --- |
| F1/F6 rezervasyon ve ödeme | `POST /basket/reserve?userId=...&campaignId=...`, `POST /basket/pay?userId=...` |
| F3 sipariş listesi | `GET /orders?customerId=...` |
| F4 aktif kampanyalar | `GET /campaigns/active` |
| F7 rapor başlatma ve sonucu okuma | `POST /api/admin/reports`, `GET /api/admin/reports/{id}` |

Ödev metnine ek olarak iki kullanım yüzeyi bilinçli olarak sunulur:

- `GET /basket?userId=...` kullanıcının mevcut sepetini ve fiyatlandırma
  detayını gösterir.
- `/api/admin/pricing/**` taslak kural seti oluşturma, kural
  ekleme/güncelleme/silme/sıralama ve yayınlama işlemlerini sunar.

## Çalıştırma

Gereksinimler: Java 21, Docker ve Docker Compose.

PostgreSQL, Redis, NATS, iki uygulama servisi ve idempotent seed tek Compose
projesiyle başlatılır:

```bash
docker compose up -d --build
```

İlk temiz kurulumda `nabiz-app`, veritabanı şemasını tek Flyway baseline dosyası
olan `V1__initial_schema.sql` ile oluşturur. Seed container'ı şemanın hazır
olmasını bekler ve veriyi yalnızca boş veritabanına yazar. Compose profilinde
uygulama içindeki küçük demo initializer kapalıdır; böylece iki seed süreci
aynı boş tablolar için yarışmaz.

`main` branch'inde backend `http://localhost:8080` adresindedir. `full-stack`
branch'inde buna ek olarak UI `http://localhost:8081` adresinde açılır.

Yerel Maven çalıştırması:

```bash
./mvnw -pl nabiz-app -am spring-boot:run
```

## Testler

Tüm reactor testleri:

```bash
./mvnw test
```

Sonuçları gereksinim bazında özetleyen bir Markdown raporu üretmek için:

```bash
./scripts/test-report.sh
```

Rapor varsayılan olarak repo kökündeki `test-results.md` dosyasına yazılır. Farklı
bir çıktı yolu ilk argüman olarak verilebilir: `./scripts/test-report.sh reports/test-results.md`.
Script normal test paketinin ardından F3'ün opt-in 50.000 siparişlik performans
testini de çalıştırır.

Maven testlerini çalıştırmak ve çalışan backend'in bütün REST endpoint'lerini
pozitif/negatif senaryolarla çağırmak için:

```bash
./scripts/api-scenario-report.sh
```

Varsayılan hedef `http://localhost:8080`, seed kullanıcısı `100001`, çıktı
klasörü ise `test-results/` dizinidir. `MAIN_REPORT.md` bütün Maven test
sınıflarını ve API senaryolarını özetler; `MAVEN_TEST_REPORT.md` ile
`API_REPORT.md` ayrıntılı kanıtları içerir ve ana rapordan bağlantılıdır. Hedef,
kullanıcı ve çıktı klasörü sırasıyla `NABIZ_BASE_URL`, `NABIZ_USER_ID` ve ilk
script argümanıyla değiştirilebilir:

```bash
NABIZ_BASE_URL=http://localhost:58080 \
  ./scripts/api-scenario-report.sh reports/son-kosu
```

Script yazma yapan endpoint'leri gerçekten çalıştırdığı için bir sipariş ve
rapor oluşturur; fiyat kural seti yaşam döngüsünde yalnızca yüzde sıfır etkili
bir kanıt kuralı kullanır.
Önceden açık bir fiyat taslağı varsa mevcut çalışmayı ezmemek için durur.
F7 senaryosu varsayılan olarak raporda 500 ürün, `processedCount == totalCount`,
500 görünür kalem ve 10 saniyenin altında tamamlanma koşullarını doğrular.
Farklı boyutlu bir geliştirme fixture'ı için beklenen sayı
`NABIZ_EXPECT_REPORT_PRODUCTS` ile değiştirilebilir.

PostgreSQL tabanlı entegrasyon testleri Testcontainers kullandığı için Docker
engine'in erişilebilir olması gerekir. F3'teki 50.000 siparişlik performans testi
normal pakette bilinçli olarak opt-in'dir:

```bash
./mvnw -pl nabiz-app -am test \
  -Dnabiz.performance=true \
  -Dtest=OrderListingSeedPerformancePostgresTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## Temel tasarım ilkesi

Eşzamanlılık altındaki doğruluk uygulama içi kilitlere değil veritabanının
atomik update ve constraint'lerine dayanır. ShedLock gibi koordinasyon araçları
işin gereksiz yere birden fazla pod'da koşmasını engeller; stok iadesi gibi
kritik davranışlar koordinasyon başarısız olsa da idempotent kalır.

## Dokümantasyon

- [Tasarım kararları](Teslimat/DECISIONS.md)
- [AI kullanımı](Teslimat/AI-USAGE.md)
- [Bilinçli sınırlamalar](Teslimat/LIMITATIONS.md)
