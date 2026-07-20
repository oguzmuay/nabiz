# DECISIONS.md

Bu doküman, "Nabız" hızlı satış platformu için verdiğim tasarım kararlarını
içerir. Her karar aynı yapıda anlatılır: **neyi seçtim, hangi alternatifleri
değerlendirdim, neden eledim, hangi trade-off'u kabul ettim** — ve kritik
davranışlarda iddianın kanıtı olan test.

## Yol gösteren ilke

Bu sistemde tekrar eden tek bir doğruluk ilkesi var: **eşzamanlılık altındaki
doğruluğu uygulama koduna değil, veritabanı kısıtına yaslamak.** Servis 5 pod
olarak çalışır; multi-pod bir sistemde "önce oku-kontrol et, sonra yaz" kalıbı
yarış koşuluna açıktır. Bu yüzden kritik garantileri atomik koşullu update'lere
ve unique constraint'lere devrediyorum. Aynı ilke dört ayrı yerde belirir:

- **F1 — stok düşümü:** kampanya kovası üzerinde koşullu atomic update
  (`UPDATE ... WHERE remaining >= :q`), bkz. Karar 1.
- **F6 — rezervasyon zaman aşımı:** `BasketItem` üzerinde `ACTIVE → EXPIRED`
  koşullu, idempotent geçiş ve aynı transaction'da stok iadesi, bkz. Karar 6.
- **F7 — tetikleme:** `report_date` üzerinde partial unique index ("günde 1").
- **F7 — resumable yazım:** `(report_id, product_id)` unique + upsert.

Koordinasyon mekanizmaları (ShedLock gibi) yalnızca çakışma *olasılığını
düşürür*; doğruluğun kendisi her durumda DB kısıtıyla korunur. Kararların çoğu
bu ilkenin farklı gereksinimlere uygulanmış hali olarak okunabilir.

---

## Karar 1 — F1 eşzamanlılığı: koşullu atomic update (optimistic/pessimistic lock değil)

Stok asla eksiye düşmemeli, aynı adet iki kişiye satılmamalı ve bu garanti
instance sayısından bağımsız olmalı. Trafik profili: kampanya açıldığı anda son
adetlere binlerce eşzamanlı deneme gelir; çakışma istisna değil, normdur.

**Değerlendirdiğim alternatifler:**

**Seçenek A — Optimistic lock (`@Version` + retry):** Çakışmada
`OptimisticLockException`, sonra retry.

- (+) Kilit tutmaz; düşük çakışmalı yüklerde en verimli yol.
- (−) Flash-sale profilinde felaket: son adetlerde çakışma olasılığı ~%100'e
  yaklaşır, neredeyse her istek retry'a düşer (retry fırtınası) ve DB gereksiz
  yüklenir.

**Seçenek B — Pessimistic lock (`SELECT ... FOR UPDATE`):** Satırı oku, kilitle,
kontrol et, düş.

- (+) Doğru; çakışan istekler serileşir, retry hiç oluşmaz.
- (−) İki DB round-trip (SELECT + UPDATE) ve açık bir kilit tutma süresi. Yoğun
  kampanya anında hot row üzerinde uzun bir bekleme kuyruğu oluşur.

**Seçenek C — Koşullu atomic update:**

```sql
UPDATE stock SET remaining = remaining - :q WHERE id = :id AND remaining >= :q
```

ardından affected-rows kontrolü (`0` → stok yetmedi).

- (+) Tek DB round-trip; doğruluk `WHERE remaining >= :q` koşuluyla veritabanının
  satır kilidine bırakılır. Uygulama seviyesinde kilit veya retry döngüsü yok.
- (+) Flash-sale profiline en uygun: çakışma yüksekken bile retry fırtınası ve
  açık bekleme kuyruğu oluşmaz.
- (−) Zengin hata bilgisi vermez; yalnızca başarılı/başarısız ayrımı verir (bu
  senaryo için yeterli).

**Seçtiğim: C.** Ölçülen şeyin hız değil doğruluk olduğu ve son adetlerde
çakışmanın neredeyse kesin olduğu bir profilde, koşullu atomic update tek
round-trip'lik verimi ve DB satır kilidine dayanan kesin doğruluğu birlikte
veriyor.

**Elenen alternatifler hangi yük profilinde daha iyi olurdu:**

- **Optimistic lock**, çakışmanın *nadir* olduğu profilde daha iyidir: aynı
  satıra eşzamanlı yazma neredeyse hiç gelmiyorsa (ör. kampanya-dışı dönemde
  seyrek güncellenen kayıtlar, geniş bir kataloğa dağılmış yazmalar) version
  kontrolü neredeyse hiç retry üretmez ve hiçbir kilit maliyeti ödenmez.
- **Pessimistic lock**, transaction'ın kilit altında *okuyup karar vermesi*
  gereken çok-adımlı akışlarda daha iyidir: karar tek bir `WHERE` koşuluna
  indirgenemiyorsa (birden çok değeri okuyup iş kuralı işletmek gerekiyorsa) ve
  retry maliyeti kabul edilemezse, satırı açıkça kilitleyip seri işlemek doğru
  araçtır. Bizim akışımızda karar tek koşula indirgenebildiği için bu maliyete
  gerek yok.

**Kabul ettiğim trade-off:** Başarısız denemeler için ayrıntılı sebep bilgisi
üretmiyorum; ve kampanya başına tek satır, teorik throughput tavanını DB'nin o
satırdaki serileşmesine bağlıyor. Bu senaryoda istenen zaten bu: kampanya başına
tek serileşme noktası = doğruluk garantisi.

### İkinci katman: `CHECK (remaining >= 0)`

Koşullu update `remaining`'i zaten eksiye düşürmez; yine de `stock` tablosunda
`CHECK (remaining >= 0)` kısıtı var. İkisi farklı iş yapar:

- **Koşullu update = kontrol akışı.** Oversell'i exception değil, temiz bir iş
  sonucuna ("stok yetmedi") çevirir.
- **CHECK = invariant backstop.** `remaining`'in negatif olamayacağını *hangi
  kod yazarsa yazsın* garanti eder: `WHERE` koşulunu unutan naif bir update, F6
  iadesindeki bir hesap hatası veya elle DB müdahalesi sessizce oversell
  yapamaz.

Yalnızca CHECK'e dayansaydım her stok bitişi çirkin bir constraint-violation
olurdu; yalnızca koşullu update'e dayansaydım gelecekteki dikkatsiz bir yazım
yolu oversell'i geri getirebilirdi.

### Satış yolu tek sayaca dokunur

Satın almada yarışılan tek şey kampanyanın kendi stok kovasıdır (Karar 2). Bir
siparişin birden çok kalemi olsa bile her kalem kendi kampanya kovasına dokunur;
**birden çok sayaç yarışmadığı için kilit sıralaması / deadlock problemi yoktur.**

**Kanıt (test):** F1 eşzamanlılık testi — 100 thread son N stoğa aynı anda
saldırır; kova hiçbir zaman eksiye düşmez, başarılı sipariş sayısı tam olarak
başlangıç stoğu kadardır ve fazladan istekler temiz biçimde "stok yetersiz" ile
reddedilir.

---

## Karar 2 — Stok modeli: ayrı `Stock` entity'si + bağımsız kampanya kovası

**Seçtiğim:** Bu serviste yarışılan tek stok, kampanyaya ayrılmış olandır; ürünün
genel/fiziksel stoğu veri modelinde hiç yer almaz (bkz. LIMITATIONS §1). Kampanya
stoğu `Campaign` satırının bir kolonu değil, kendi başına bir `Stock`
entity'sidir (Campaign 1—1 Stock) ve adedi kampanya oluşturulurken doğrudan
belirlenir (bağımsız kova).

Bu ayrımı tasarlarken önce Flyweight'a benzetip benzetemeyeceğimi düşündüm:
sonuçta stok bilgisi `Campaign` içinden çıkarılıp ayrı bir nesne üzerinden
referans ediliyor. Ancak Flyweight'ın asıl özelliği, ortak ve çoğunlukla
değişmeyen durumun birden çok nesne tarafından paylaşılmasıdır. Burada ise her
kampanyanın kendine ait, sürekli değişen ve başka kampanyalarla paylaşılmayan bir
`Stock` kaydı var. Bu nedenle kararı Flyweight olarak değil, **table splitting'e
yakın bir vertical partitioning / hot-row isolation** yaklaşımı olarak
adlandırdım: sık okunan ve seyrek değişen kampanya verisi ile yoğun yazılan,
kilitlenen stok sayacı ayrı satırlarda tutuluyor. DDD açısından da `Stock`,
`Campaign` yaşam döngüsüne bağlı bir aggregate member entity olarak kalıyor.

**Değerlendirdiğim alternatifler:**

1. *Stok adedini `Campaign` üzerinde kolon olarak tutmak.* Sistemin iki zıt yük
   profili var: F1'de stok satırı en çok **yazılan** ve doğruluk-kritik satır
   (hot row); F4'te kampanya vitrini en çok **okunan** ve cache'lenmek istenen
   veri. Aynı satırda tutsaydım en sıcak yazma alanı ile en çok okunan
   projeksiyon çakışırdı. Ayrı entity hot row'u izole eder: dar satır, temiz
   kilitlenir; F3/F4 okuma yolları `Stock`'a hiç dokunmaz.
2. *Tahsis-anı transfer (B modeli) — başta seçtiğim, sonra vazgeçtiğim.* İlk
   tasarımda ürünün genel bir stoğu olduğunu varsayıp kampanya adedini bu
   kaynaktan tek transaction'da debit edip kovaya aktarmayı, kampanya bitince
   kalanı iade etmeyi (reconcile) planladım. Gereksinimleri yeniden okuyunca
   ürünün kendi stoğunun bu servis için önemli bir veri olmadığına karar verdim:
   yarışılan şey her zaman kampanyaya ayrılmış adettir. Ürün stoğu modelden
   çıkınca B'nin transfer edeceği kaynak kalmadı; transfer ve reconcile
   anlamsızlaştı. Bağımsız kova hem senaryonun literal okuması ("kendine
   ayrılmış sınırlı bir stok") hem kalan tek tutarlı seçenekti.

**Kabul ettiğim trade-off:** Fazladan bir tablo ve bir join; ayrıca kampanyalar
arası oversell'i yapısal engelleyen mekanizma (B'nin sağladığı) yok. Bu servis
ürünün fiziksel stoğunu sahiplenmediği için bu bir kayıp değil: kampanya stoğu
operasyonel bir tahsis kararıdır ve o kadarı doğru korunur (satışta eksiye
düşmez).

---

## Karar 3 — F2 fiyatlandırma esnekliği: tipli condition/effect katalogları + admin kural tanımları (EAV değil)

F2, "mevcut kodu değiştirmeden her hafta yeni kural eklenebilsin" istiyor. Bunu
iki farklı katmandan çözebilirdim:

**Seçenek A — Esnek veri modeli (EAV):** Ürüne keyfi alan eklemeye izin veren
bir `ProductMetadata` tablosu kurup kuralları bu esnek alanlar üzerinden
işletmek.

- (+) Ürüne koda dokunmadan yeni nitelik eklenebilir.
- (−) Tip güvenliği yok; sorgu ve index'leme zor ve pahalı.
- (−) F2'nin asıl istediğini karşılamıyor: F2 *kuralın* eklenebilmesini istiyor,
  verinin şeklinin runtime'da değişmesini değil.

**Seçenek B — `List<PricingRule>` + Spring `@Order`:** Her kural bir Spring
bean'i, zincir sırası anotasyonla.

- (+) Yeni Java sınıfı eklemek kolay.
- (−) Adminin runtime'da (deployment olmadan) kural tanımı eklemesini ve zincir
  sırasını yönetmesini karşılamıyor.

**Seçenek C — Genişletilebilir kural mimarisi (Strategy):** Eşleşme davranışları
`PricingCondition`, fiyat değişiklikleri `PricingEffect` implementasyonlarıdır;
Spring bu tipli katalogları keşfeder. Admin katalogdan koşulları ve tek bir
etkiyi seçerek runtime'da **kural tanımları** oluşturur. Koşulların baktığı
nitelikler (`Product.originCountry`, `Product.category`, kullanıcı segmentleri,
`Campaign.type`) tipli, birinci-sınıf alanlardır.

**Seçtiğim: C.** Esneklik iki seviyede sağlanır ve ikisi de "değiştirmeye
kapalı" kalır: admin mevcut katalogdan **koda dokunmadan** yeni kural tanımı
ekler; geliştirici tamamen yeni bir koşul/etki türünü **mevcut hesaplama
servisine dokunmadan** yeni Strategy sınıfı olarak ekler. "Menşei CN olan
ürünlere %50" gibi yeni bir kural için gereken tek şey tipli bir alan + onu
okuyan bir condition'dır; EAV'nin maliyetini ödemeye gerek yok.

**Uygulamada bu kararı tamamlayan sınırlar:**

- Koşul/etki implementasyonları JPA entity'lerini değil, salt-okunur
  `PricingContext` snapshot'ını okur — kural testleri persistence sürüklemez,
  lazy-loading/N+1 riski oluşmaz.
- Admin değişiklikleri `DRAFT` kural setinde hazırlanır ve tek transaction'da
  atomik `PUBLISH` edilir; kullanıcılar zincirin yarım halini asla görmez. Tek
  global `ACTIVE` sürüm garantisi partial unique index ile DB'dedir.
- Runtime fiyatlandırma **fail-closed**'dur: bir condition/effect exception
  üretirse kural sessizce atlanmaz, yeniden fiyatlandırma bütünüyle başarısız
  olur ve transaction rollback olur. Müşteri, bir kural sessizce atlandığı için
  açıklanamayan bir tutarla ücretlendirilmez.

**Kabul ettiğim trade-off:** Kuralın bakacağı her yeni nitelik için tipli modele
ve gerekirse yeni bir condition/effect implementasyonuna ihtiyaç vardır; admin
tamamen yeni davranış veya veri şekli icat edemez. Sınırsız runtime esnekliğini;
tip güvenliği, doğrulanabilir parametreler ve güvenli çalıştırma karşılığında
bilinçli olarak feda ediyorum. Fail-closed tercihi de kullanılabilirlikten
doğruluğa doğru bir tercihtir: tek hatalı kural yeni fiyatlandırmaları
durdurabilir.

**Kanıt (test):** İki genişleme iddiası ayrı ayrı testlenir: yeni bir
condition/effect implementasyonu mevcut servisi değiştirmeden kataloğa girer;
admin publish'i deployment olmadan yeni/yeniden fiyatlandırılan sepete uygulanır.
Bileşik hesap unit testle sınanır (1000 → 200 sabit indirim → kalan 800
üzerinden %10 = 80 → 720).

---

## Karar 4 — F4 vitrin cache'i: dağıtık cache (Redis), local cache değil

`GET /campaigns/active` çok sık okunur, verisi nadiren değişir; ama stok bitince
"tükendi" durumu 5 saniye içinde vitrine yansımalı. Sistem 5 pod.

**Seçenek A — Pod-içi local cache (Caffeine vb.):**

- (+) En hızlı okuma, ağ maliyeti yok.
- (−) Her pod'un ayrı kopyası olur; bir pod stok tükenişini invalide etse diğer
  4 pod bayat kalır. 5 sn kısıtı, çok-pod'da tutarlı invalidasyon olmadan
  **yapısal olarak** garanti edilemez.

**Seçenek B — Dağıtık cache (Redis):**

- (+) Tek tutarlılık noktası; invalidasyon (veya kısa TTL) tüm pod'lar için aynı
  anda geçerli olur, 5 sn kısıtı sağlanır.
- (−) Ekstra bağımlılık (compose'da Redis) ve her okumada ağ round-trip'i.

**Seçtiğim: B.** F4'ün tutarlılık kısıtı local cache ile sağlanamıyor; dağıtık
cache zorunlu. "Tükendi" yansıması, stok sıfırı geçince cache invalidasyonu +
kısa TTL ile 5 sn bütçesinin altında tutulur.

**Kabul ettiğim trade-off:** Bir altyapı bağımlılığı ve okuma başına ağ
gecikmesi. Karşılığında bilinçli bir **fault-domain ayrımı** kazanıyorum: Redis
yalnızca cache rolündedir; kritik doğruluk garantileri (F1 stok, F6
koordinasyon) Redis'e bağlı değildir. Redis çökerse F4 geçici bayatlar ama satış
doğruluğu ve koordinasyon etkilenmez.

---

## Karar 5 — F5 olay yayını: Transactional Outbox + polling relay + idempotent tüketim

"DB'ye yazılmış ama yayınlanmamış (veya tersi) sipariş olmamalı" kısıtı, DB ve
NATS'e ayrı ayrı yazmanın (dual-write) atomik olamamasından kaynaklanan bir
tutarlılık problemidir.

**Değerlendirdiğim naif yol:** Önce DB commit, sonra NATS publish (veya tersi).
İki işlem arasında process çökerse ya yayınlanmamış sipariş ya da hayalet olay
kalır — tam da kısıtın yasakladığı durum. Reddedildi.

**Seçtiğim — Transactional Outbox:**

- Sipariş yazılırken **aynı DB transaction'ında** `outbox` tablosuna olay satırı
  da INSERT edilir (Order + OrderItem + stok düşümü + outbox → tek commit). Ya
  hepsi olur ya hiçbiri; artık tek sisteme yazıldığı için dual-write ortadan
  kalkar.
- Ayrı bir **relay**, `published_at IS NULL` satırlarını okuyup NATS'e basar,
  başarınca işaretler. NATS erişilemezse satır outbox'ta kalır, relay retry
  eder; olay kaybolmaz.

**Relay tetikleme — polling'i seçtim.** Alternatif olan CDC / logical decoding
(Debezium) düşük gecikme sağlar ama Kafka Connect / WAL erişimi gibi ciddi
işletme yükü getirir; bu ölçekte polling fazlasıyla yeterli (bkz. LIMITATIONS
§2).

**Duplicate yayın:** Outbox + relay yapısı **at-least-once**'tır (relay NATS'e
bastıktan sonra, işaretlemeden önce çökerse aynı olay tekrar basılır); bu
kaçınılmazdır, "exactly-once publish" mümkün değildir. Yayın tarafındaki çözüm:
her olay, NATS mesajında taşınan **kararlı bir `event_id`** (outbox PK'sı)
taşır. Tüketici, gördüğü `event_id`'leri `processed_events` tablosunda tutar;
tekrar gelen olayı fark eder, loglar ve atlar. Tüketici aynı uygulama içinde bir
listener bileşenidir (bkz. LIMITATIONS §4).

**Kabul ettiğim trade-off:** Fazladan bir tablo ve bir relay süreci; ayrıca
at-least-once nedeniyle tüketicinin idempotent olması zorunlu. Karşılığında
DB↔NATS tutarlılığı çökme/erişilemezlik senaryolarında bile korunur.

**Kanıt (test):** NATS erişilemezken olay kaybolmaz (outbox'ta bekler, relay
retry eder); aynı `event_id` ikinci kez geldiğinde tüketici bunu fark edip
loglar.

---

## Karar 6 — F6 multi-pod koordinasyonu: ShedLock (DB kilidi) + idempotent iptal — iki katmanlı savunma

Süresi dolan rezervasyonları iptal edip stoğu kampanya kovasına iade eden
periyodik iş, 5 pod varken aynı anda yalnızca bir pod'da çalışmalı; o pod ölürse
iş sahipsiz kalmamalı.

**Değerlendirdiğim naif yol:** Her pod'da `@Scheduled` — iş 5 kez paralel
çalışır. Reddedildi.

**Koordinasyon seçenekleri:**

**Seçenek A — DB tabanlı kilit (ShedLock):** `@SchedulerLock`, `shedlock`
tablosuna satır yazarak kilidi kapan pod'u çalıştırır; `lock_until` dolunca
(kilidi tutan pod ölürse) başka pod devralır.

- (+) Ekstra altyapı yok; kritik koordinasyon kilidi transactional store'da —
  cache'in fault domain'inden ayrı.
- (+) `lock_until`, "pod ölürse devralınır" garantisini doğrudan verir.

**Seçenek B — Redis lock (`SET NX PX` / Redisson):**

- (+) TTL-tabanlı lock doğal, ekstra tablo yok.
- (−) F6'nın doğruluğunu Redis'in fault domain'ine bağlar; Redis restart'ında
  lock state uçabilir, kısa bir çift-çalışma penceresi açılır. Redis'i yalnız
  cache rolünde tutma tercihime (Karar 4) ters.

**Seçenek C — Kubernetes CronJob:**

- (+) Periyodik işi uygulama pod'larından ayırır; seyrek/uzun işler için uygun.
- (−) Dakikalık bu işte her tetikleme yeni bir JVM başlatır; ~30 saniyelik
  warm-up, bir dakikalık perioda göre orantısızdır.

**Seçtiğim: A.** Koordinasyonun kritik garantisini, veri tutarlılığının zaten
yaşadığı yere — DB'ye — koyuyorum; Redis çökse bile F6 etkilenmez. Çalışan
JVM'leri yeniden kullandığım için CronJob'un başlatma maliyetini de ödemem.

**İkinci savunma katmanı — idempotent zaman aşımı:** Leader election "tam olarak
tek pod" garantisini yalnızca **best-effort** verir (GC pause veya uzayan iş
sırasında lock süresi dolarsa kısa bir çift-çalışma penceresi açılabilir). Bu
yüzden koordinasyon tek savunma hattım değil: native query yalnızca `ACTIVE`
durumundaki `BasketItem` satırlarını `EXPIRED` yapar ve stoğu yalnızca gerçekten
geçiş yapan satırların `SUM(quantity)` toplamı kadar, aynı transaction'da iade
eder. İki worker aynı rezervasyonu görse bile ikincinin koşullu update'i 0 satır
etkiler; stok iki kez iade edilmez.

**Uygulama sınırları:** Her çalışma en fazla 10 × 500 satır işler; her 500'lük
batch bağımsız transaction'dır (`REQUIRES_NEW`) — backlog eritilirken kilit
süresi ve transaction boyutu sınırlı kalır. Adaylar `created_at, id` sırasıyla
`FOR UPDATE SKIP LOCKED` ile seçilir: kısa süreli ShedLock çakışmasında ikinci
worker ilkini beklemek yerine başka uygun satırlara ilerler; domain doğruluğu
yine `status = 'ACTIVE'` koşulundadır. Timeout (`PT10M`), batch boyutu (500) ve
batch sayısı (10) konfigürasyondan değiştirilebilir.

**Zamanın tek kaynağı PostgreSQL'dir:** Query, Java'dan cutoff timestamp'i
almaz; yalnızca timeout saniyesini alır ve eşiği `CURRENT_TIMESTAMP -
make_interval(...)` ile hesaplar. Entity `createdAt` alanları da DB tarafından
üretilir. Böylece 5 pod'un saat farkı ne rezervasyon yaşını ne ShedLock
koordinasyonunu etkileyebilir. (Java `Instant.now()` alternatifi daha kolay
mock'lanırdı; pod-DB saat farkını domain kararına taşıdığı için eledim.)

**Kabul ettiğim trade-off:** Bir `shedlock` tablosu ve best-effort tek-pod
garantisi. Doğruluğu koordinasyona değil idempotent update'e yasladığım için, en
zayıf koordinasyon senaryosunda bile veri bütünlüğü korunur.

**Kanıt (test):** `ReservationExpirationPostgresTest` gerçek PostgreSQL
(Testcontainers) üzerinde 9/11 dakikalık sınırı, `SUM(quantity)` stok iadesini,
501 adaydan en eski 500'ün seçilmesini ve **iki eşzamanlı worker'ın aynı
rezervasyonu yalnızca bir kez iade ettiğini** doğrular.

---

## Karar 7 — F7 hesaplaması: virtual threads fan-out + per-item hata izolasyonu + timeout

500 ürün × 50-100ms zenginleştirme; sıralı naif çözüm ~50sn, hedef <10sn. İş
yapay gecikme, yani **I/O-bound (bekleme baskın)** — çözüm çekirdek eklemek
değil, beklemeleri üst üste bindirmek. İki ayrı problem var: paralelleştirme ve
hata izolasyonu.

### Paralelleştirme

**Seçenek A — `parallelStream()`:** En az kod.

- (−) Ortak `ForkJoinPool.commonPool`'u kullanır; havuz boyutu çekirdek sayısına
  bağlıdır (I/O-bound iş için yanlış boyut), tüm uygulamayla paylaşılır ve
  kontrol edilemez.

**Seçenek B — İzole `ExecutorService` + `CompletableFuture`:** Kendi havuzunu
tanımlar, boyutunu I/O profiline göre ayarlarsın (bekleme baskın olduğu için
çekirdekten çok yüksek, ör. 32-64).

- (+) Havuz izole ve boyut kontrollü; Java 17 uyumlu klasik yol.
- (−) Havuz boyutu elle ayarlanan ve gerekçelendirilmesi gereken bir sayı olur.
  Java 17'de kalınsaydı seçeceğim yol buydu: 500 iş × ~75ms / 10sn hedefi için
  en az ~4× paralellik, pay bırakıp 32-64 thread; connection pool ile hizalanmış,
  `@Bean` olarak yönetilen izole bir havuz.

**Seçenek C — Java 21 virtual threads:** Her ürün bir virtual thread
(`Executors.newVirtualThreadPerTaskExecutor()`).

- (+) I/O-bound fan-out'un doğal aracı; "havuz kaç thread olmalı" sorusunu tümden
  ortadan kaldırır. 500 eşzamanlı bekleme ucuzdur.
- (−) Java 21 gerektirir (ödev tabanı 17+) — bilinçli bir üst sürüm tercihi.
  `pom.xml` ve Docker base image (`eclipse-temurin:21-jre`) tutarlı biçimde
  21'dedir.

**Seçtiğim: C.** İş baskın olarak beklediği için her ürünü kendi virtual
thread'inde çalıştırıp beklemeleri üst üste bindiriyorum; B'nin en kırılgan yeri
olan "havuz boyutu neden bu?" sorusunu eledim.

**Kritik nokta — sınır kaybolmaz, alt kaynağa taşınır:** Virtual thread sayısı
sınırsız açılabilir, ama zenginleştirme DB/harici kaynağa gidiyorsa gerçek
paralellik tavanı **connection pool**'dur. Bu yüzden gerçek eşzamanlılık,
havuz/bulkhead boyutuyla bilinçli sınırlanır (bkz. LIMITATIONS §5).

### Hata izolasyonu

Her ürünün işi kendi hatasını taşımalı; biri patlayınca rapor çökmemeli:

- Her göreve `.exceptionally(ex -> ProductResult.failed(productId, ex))` —
  patlayan adım, exception yerine "bu ürün başarısız" taşıyan bir sonuca dönüşür.
- Rapor iki bölümlü döner: başarılı ürünler + başarısızların listesi (id +
  sebep). Admin "480 hesaplandı, 20 şu sebeple başarısız" görür.
- **Reddettiğim alternatif — global try-catch:** Ya tüm raporu düşürür ya hangi
  ürünün patladığını gizler. "Tamamı çökmemeli" kısıtının doğru okuması sessizce
  eksik rapor değil, kısmi sonucu **görünür** kılmaktır.
- **Per-item timeout:** `orTimeout`/`completeOnTimeout` ile yavaş bir adım tüm
  10sn bütçesini yiyemez; süresi geçen ürün de "timeout" olarak kısmi sonuca
  düşer.

**Kabul ettiğim trade-off:** Java 21 bağımlılığı ve gerçek paralelliği connection
pool ile sınırlama zorunluluğu. Karşılığında havuz-boyutu ayarı elden çıkar,
I/O-bound fan-out en doğal araçla çözülür.

**Kanıt (test):** Rapor <10sn'de döner; bir zenginleştirme adımı hata verdiğinde
rapor kısmi sonuçla ayakta kalır ve başarısız ürün görünürdür.

---

## Karar 8 — Sepet ve sipariş ayrı varlıklar; fiyat snapshot'ı ödeme anında alınır

**Seçtiğim:** İki ayrı yaşam döngüsü, iki ayrı varlık çifti:

- **`Basket` / `BasketItem`** — stoğun rezerve edildiği ama henüz ödenmediği
  kalemler. Sepete ekleme (`reserve`), kampanya kovasından atomik stok düşer —
  F1/Karar 1 bu yolda çalışır; flash-sale'de yarışılan an sepete eklemedir,
  ödeme değil. Rezervasyon süresi (F6) kalem bazındadır: her `BasketItem`
  `ACTIVE → EXPIRED | CONVERTED` durum geçişi ve kendi 10 dk penceresini taşır.
- **`Order` / `OrderItem`** — yalnızca **ödeme anında** oluşan, değişmez kayıt.
  Fiyat snapshot'ı tam bu anda alınır ve satış anının girdilerini dondurur:
  `basePrice`, `campaignType` + `discountValue`, çözülmüş `campaignPrice`,
  `campaignName` ve F2 sonrası efektif `unitPrice`. Geçmiş siparişlerin tutarı,
  kampanya/kural sonradan değişse bile bu snapshot'tan okunur.

**Değerlendirdiğim alternatifler:**

1. *Tek `Order` varlığı: `RESERVED` sepeti, `PAID` ödenmişi temsil eder.* Tek
   tabloda iki zıt anlam oluşur: RESERVED satır kısa ömürlü, sepet değişince
   geçersizleşen bir fiyat teklifi taşırken PAID satır değişmez muhasebe
   snapshot'ıdır. En çok yazılan RESERVED satırları ile değişmez PAID geçmişi
   aynı tabloda karışır; F1 rezervasyonu/F6 iptali ile F3/F7 okuma yolları
   çakışır. (Karar 2'deki "en çok yazılanı en çok okunandan izole et" ilkesinin
   üst katmandaki hali.)
2. *F3'te tutarı kampanyanın canlı fiyatından okumak.* Kampanya fiyatı değişebilir
   ve kampanya sona erebilir; geçmiş siparişlerin tutarı zamanla "kayardı".
3. *Rezervasyon süresini sepet bazında tutmak.* Kullanıcı kalem eklemeye devam
   ederek saati sıfırlar ve stoğu süresiz tutabilirdi; kalem bazlı pencere her
   rezervasyonu kendi zamanından yaşlandırır.
4. *Kampanyada mutlak `specialPrice` saklamak.* Senaryonun kendi örneği indirimi
   göreli tanımlıyor ("%60 indirimle"); mutlak fiyat, `basePrice` değişince elle
   güncellenmesi gereken ikinci bir örtük senkron noktası yaratır. Fiyat,
   `basePrice` + indirim mekaniğinden (`PERCENTAGE_DISCOUNT`, `FIXED_DISCOUNT`,
   `FIXED_PRICE`) türetilir; "donmuş fiyat" ihtiyacını `FIXED_PRICE` tipi
   karşılar.

**Kabul ettiğim trade-off:** Fazladan iki tablo ve ödeme anında sepet→sipariş
dönüştüren bir adım; ayrıca fiyat verisi snapshot'ta bilinçli olarak denormalize
edilir (girdiler + çözülmüş sonuç birlikte donar — yuvarlama kuralı sonradan
değişse bile kullanıcının o an gördüğü sayı korunur). Karşılığında sepet (kısa
ömürlü teklif, sıcak rezervasyon) ile sipariş (donmuş fiyat, değişmez geçmiş)
fiziksel ve semantik olarak ayrılır; her biri kendi sorgu profiline temiz oturur.

---

## Karar 9 — F3 sipariş listeleme: tek sorguluk düz DTO projeksiyonu + uygulamada gruplama

**Seçtiğim:** `GET /orders?customerId=` için sipariş, kalem, ürün ve kampanya
alanları **tek JPQL sorgusunda** düz bir interface projeksiyonuna alınır;
satırlar serviste, sorgunun deterministik sırası korunarak sipariş bazında iç
içe response DTO'larına gruplanır. Persistence entity'leri REST yüzeyine
çıkmaz; geçmiş kampanya adı/fiyatı `OrderItem` snapshot'ından okunur (Karar 8).

**Değerlendirdiğim alternatifler:**

- *Collection `JOIN FETCH`:* entity ağacını tek sorguda yükler ama entity
  tekrarlarını, persistence durumunu ve lazy ilişki bilgisini okuma yüzeyine
  taşır.
- *`@EntityGraph`:* aynı geniş entity ağacını daha örtük kurar.
- *`@BatchSize`:* sorgu sayısını azaltır ama "sipariş sayısından bağımsız
  tek statement" garantisini vermez.

**Kabul ettiğim trade-off:** Düz satırlar uygulamada gruplanır ve aynı sipariş
alanları her kalem satırında JDBC üzerinden tekrar taşınır. Karşılığında sorgu
sayısı sabittir ve response alanları açıkça seçilir.

**Kanıt (ölçüm):** `OrderListingQueryCountPostgresTest`, N ve 2N sipariş için
Hibernate `prepareStatementCount` değerini ayrı ayrı **1** olarak assert eder —
sorgu sayısı sipariş sayısından bağımsızdır. `OrderListingSeedPerformancePostgresTest`,
500 ürün / 5.000 kullanıcı / 50.000 siparişlik seed üzerinde 20 ısınma sonrası
200 örnek ölçer; 20 Temmuz 2026 yerel Testcontainers/PostgreSQL 16 koşusunda
p95 = **25.865 ms** (< 200 ms hedefi). Çalıştırma:

```bash
./mvnw -pl nabiz-app -am test -Dapi.version=1.44 -Dnabiz.performance=true \
  -Dtest=OrderListingSeedPerformancePostgresTest -Dsurefire.failIfNoSpecifiedTests=false
```

Çalışan Compose endpoint'inin HTTP + security + JSON maliyetini ayrıca ölçmek
için `scripts/benchmark-orders.sh` aynı 20/200 ve nearest-rank p95 yöntemini
kullanır.

---

## Benim eklemem — F7'yi dayanıklı, asenkron rapor job'ına dönüştürmek

**Gereksinimlerde yazmayan ama üretimde başa gelecek problem:** F7'nin senkron
endpoint hali, 10 saniyelik bir hesabı tek bir HTTP isteği içinde tutar. Bu
üretimde kırılgandır: istek timeout'a girer, client bağlantısı koparsa iş boşa
gider, retry işi baştan yapar ve hesap sırasında pod ölürse geriye hiçbir şey
kalmaz. Raporu bir **kaynak**, üretimini **dayanıklı bir job** olarak
modelleyerek bunu çözüyorum. Üç alt problem:

### (a) Asenkron job yaşam döngüsü

`POST /api/admin/reports` senkron hesap yapmaz; PENDING bir `report` kaydı
oluşturup **202 Accepted + reportId** döner. Hesap arka planda, Karar 7'deki
virtual-thread fan-out'la yürür. `GET /api/admin/reports/{id}` durumu döner:
PENDING/RUNNING ise ilerleme ("500'den 340 işlendi" — DB'deki
`processed_count`/`total_count`), COMPLETED ise kısmi sonuç dahil tam rapor
("480 ok / 20 fail"). Rapor günü ve `data_cutoff_at` PostgreSQL saatinden
dondurulur; aggregation yalnız `[report_date 00:00, data_cutoff_at)`
penceresindeki PAID siparişleri okur — resume aynı veri penceresini kurar.

### (b) Node ölünce kaldığı yerden devralma — resumable

Bu, F6'daki "tek pod çalışsın"dan farklı bir problem: iş **zaten başlamış**, onu
yürüten pod ölmüş ve yarıda kalan durumu var. "Baştan başla" alternatifi basitti
ama 10sn'lik işi tekrarlar ve ilerlemeyi çöpe atar. **Resumable'ı seçtim:**

- Her ürün sonucu, hesaplandıkça bir `report_item` satırı olarak kalıcı yazılır.
- `(report_id, product_id)` **unique constraint + upsert:** devralma anında bir
  ürün yarıda kalmış olabilir; idempotent yazım sayesinde devralan pod aynı
  ürünü tekrar işlese bile çift satır oluşmaz (F1 ile aynı felsefe: doğruluk DB
  constraint'inde).
- **İlerleme hot-row değildir:** Her ürün transaction'ı aynı `report` satırında
  `COUNT(*)` yazmaz. Worker tek bir koordinatörden her 50 kalemde bir ilerleme ve
  heartbeat flush eder; bütün future'lar tamamlanınca kesin `COUNT(report_item)`
  bir kez daha alınır ve terminal geçiş aynı transaction'da yapılır. Böylece 500
  paralel stale snapshot'ın sayacı geriye yazması ve tek satırda lock kuyruğu
  oluşturması engellenir.
- **Stale job tespiti:** `report.heartbeat_at`'i yürüten pod periyodik günceller.
  RUNNING ama heartbeat'i eşik süredir güncellenmeyen job'ın sahibi ölmüş
  demektir; ShedLock ile korunan bir "reaper" bu job'ları PENDING'e çeker.
  Devralan pod `report_item`'a bakıp yalnız kalan ürünleri işler.
- Heartbeat yazımında PostgreSQL `clock_timestamp()` kullanılır; transaction
  satır kilidinde beklediyse `CURRENT_TIMESTAMP` gibi eski transaction başlangıç
  zamanını yazmaz.
- Claim sırasında üretilen benzersiz **`run_token` fencing anahtarıdır:** reaper
  eski owner'ı düşürdüğünde token değişir; geç kalan (aslında ölmemiş) worker
  yeni owner adına kalem, heartbeat veya terminal durum yazamaz.

### (c) Tetikleme: günde 1 + açık, versiyonlu regenerate

- **"Günde 1" yapısal olarak, race'e kapalı:** Naif "SELECT var mı → INSERT"
  multi-pod'da iki eşzamanlı tetiklemeye açıktır. Bunun yerine `report_date`
  üzerinde, `status IN (PENDING, RUNNING)` satırlarına uygulanan **partial
  unique index**: ikinci eşzamanlı tetikleme constraint ihlaliyle düşer ve
  "bugün için zaten bir rapor üretiliyor" olarak yorumlanır.
- **Regenerate = versiyonlama, silme değil:** Sil-yeniden-yarat basitti ama
  denetim izi kaybolurdu. Aynı `report_date` için artan `version` (unique
  `(report_date, version)`); yeni sürüm COMPLETED olana kadar kullanıcı önceki
  COMPLETED sürümü görmeye devam eder (boş ekran yok), sonra "geçerli rapor"
  yenisine kayar ve eski sürüm `superseded` işaretlenir.

**Kabul ettiğim trade-off:** Ürün-seviyesi kalıcılık (her ürün için bir yazım),
upsert maliyeti ve "günün geçerli raporu hangisi" sorgusunu yönetme yükü.
Karşılığında pod ölse bile rapor sıfırdan başlamaz, iş sahipsiz kalmaz ve
regenerate sırasında kullanıcı hiçbir an rapor görmeden kalmaz.
