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
| Ek çalışma | Asenkron/resumable rapor job'ı, heartbeat, reaper ve sürümlü regenerate |

Backend'deki scheduler'lar `BasketExpirationScheduler`, `OutboxRelayScheduler` ve
`ReportJobScheduler`; ağır işleri yürüten worker'lar ayrı sınıflardır. Bu
sınıflar ve testleri iki branch'te de aynıdır.

## Çalıştırma

Gereksinimler: Java 21, Docker ve Docker Compose.

Önce PostgreSQL, Redis ve NATS'i; sonra uygulamaları ve idempotent seed'i
başlatın:

```bash
docker compose -f infrastructure/docker-compose.yml up -d
docker compose -f deploy/docker-compose.yml up -d --build
```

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

- [Tasarım kararları](docs/DECISIONS.md)
- [AI kullanımı](docs/AI-USAGE.md)
- [Bilinçli sınırlamalar](docs/LIMITATIONS.md)
- [Uygulama yol haritası](docs/ROADMAP.md)
