# AI-USAGE.md

AI araçlarını (Claude ve Codex) esas olarak **tasarım kararlarını tartışmak ve
alternatifleri basınç altında sınamak** için kullandım; kod üretiminden çok bir
"sparring partner" olarak. Aşağıda nerede kullandığımı, hangi önerileri
**reddettiğimi veya düzelttiğimi** ve doğruluğu nasıl teyit ettiğimi somut
örneklerle açıklıyorum. Kararların tamamı bana ait — AI'yı gerekçeleri zorlamak
için kullandım, kararı devretmek için değil.

---

## Nerede kullandım

- **Alan modeli:** Kampanya stoğunun bağımsız bir kova mı olacağı, yoksa bir
  kaynak stoktan tahsis-anı transfer mi edileceği (A vs B modeli) üzerine
  seçenekleri karşılaştırdım; süreç içinde B'den A'ya geçtim.
- **F1 eşzamanlılık stratejisi:** Optimistic / pessimistic / koşullu atomic
  update trade-off'larını flash-sale yük profiline göre değerlendirdim.
- **F2 fiyatlandırma:** Kod seviyesinde OCP talebi ile adminin deployment
  olmadan politika düzenleme talebini birlikte modellemek için kullandım;
  tasarım tipli condition/effect kataloğu, DRAFT→PUBLISH sürümleri ve revizyonlu
  cache olarak netleşti.
- **Sepet/sipariş ayrımı:** `reserve`/`pay` akışına tek `Order` varlığına
  dayanan modellerle geldim; AI ile tartışırken bunlardan vazgeçip üçüncü bir
  modele karar verdim (aşağıda 5. madde).
- **F5/F6/F7 dağıtık davranış:** Outbox, ShedLock ve resumable job tasarımlarını
  tartışıp gerekçeleri sağlamlaştırdım.
- **DECISIONS.md yapılandırması:** Karar bloklarını "önce seçenekler, sonra
  karar, sonra trade-off" formatına oturtmakta kullandım.
- **Dağıtım sadeleştirmesi:** Ayrı altyapı/uygulama Compose dosyalarını tek
  başlangıç komutunda birleştirmek ve temiz kurulum migration zincirini tek
  Flyway baseline dosyasına sıkıştırmak için Codex kullandım; Compose config,
  temiz PostgreSQL kurulumu ve Maven derlemesiyle çıktıyı doğruladım.
- **Tasarım sorgulama (`grill-me-docs` skill'i):** Kurulan yapılardaki açıklık ve
  eksiklikleri, kararları basınç altında sorgulayan `grill-me-docs` skill'i ile
  tartıştım; amaç savunma seansından önce zayıf gerekçeleri kendim yakalamaktı.

---

## Reddettiğim / düzelttiğim öneriler

### 1. F2 esnekliğine EAV (`ProductMetadata`) fikriyle geldim; tartışma sonunda vazgeçip kural mimarisine geçtim

F2'nin esnekliğine, ürüne keyfi alan ekleyen bir `ProductMetadata` (EAV)
tablosu fikriyle geldim. Bu fikri AI ile basınç altında tartışınca EAV'nin
F2'yi yanlış katmanda çözdüğünü gördüm: F2 *kuralın* eklenmesini istiyor,
verinin şeklinin değişmesini değil. **Bu fikirden vazgeçip** tipli alanlar +
kural mimarisine geçtim. Vazgeçişim körlemesine değildi: kendi örneğim olan
"Çin menşeili ürüne %50 indirim" senaryosunu test ettim ve gerçekten de
`Product.originCountry` tipli bir alan + Strategy kuralının yeterli olduğunu,
EAV'ye ihtiyaç olmadığını doğruladım.

### 2. Kampanya stoğuna tahsis-anı transfer (B modeli) fikriyle geldim; sonra vazgeçip bağımsız kovaya (A) geçtim

Kampanya stoğuna tahsis-anı transfer (B modeli) fikriyle geldim: ürünün gerçek
stoğunun dürüst kalmasını ve kampanyalar arası oversell'in yapısal
engellenmesini önemsiyordum. Alternatif olan bağımsız kovayı (A) AI ile basınç
altında karşılaştırdım; A'nın sadelik avantajı geçerliydi ama o an domain
önceliğimle örtüşmüyordu, B'de kaldım. **Sonra bu fikirden vazgeçtim:**
gereksinimleri yeniden okuyunca ürünün kendi stoğunun bu servis için önemli bir
veri olmadığını fark ettim; yarışılan şey her zaman kampanyaya ayrılmış adet.
Ürün stoğu modelden çıkınca B'nin transfer edeceği kaynak da kalmıyordu. AI
karşılaştırmayı hızlandırdı; nihai kararı kendi domain yeniden-değerlendirmemle
verdim, DECISIONS'ta B→A geçişi olarak yazılıdır.

### 3. "Redis zaten var, F6 kilidini de Redis'e koy" kısayolunu reddettim

Redis'i cache için sisteme soktuğumda koordinasyon kilidini de Redis'e taşımak
cazip görünüyordu. Ama F6 doğruluğunu Redis'in fault domain'ine bağlamak
istemedim; kritik kilidi transactional store'da (DB, ShedLock) tutup Redis'i
yalnızca cache rolünde bıraktım. "Zaten orada" kolaylığına karşı bilinçli bir
fault-domain ayrımı.

### 4. SSE ile canlı progress fikrimi AI kapsam açısından sorguladı — kısmen katıldım

Rapor ekranına her ürün işlendikçe SSE ile canlı event yollamak istedim. AI
bunun (a) multi-node'da pub/sub gerektirdiğini, (b) bir UI özelliği olduğu için
"Benim eklemem"in backend derinliğini zayıflatabileceğini belirtti. Katıldım ve
SSE'yi LIMITATIONS'a taşıdım — ama canlı iletimi bilmediğim için değil: daha
önce WebSocket + Redis pub/sub ile multi-node mesaj iletimi yaptım; bu bilinçli
bir kapsam kararıdır.

### 5. Sipariş modeline tek `Order` varlığı fikriyle geldim; zayıflığını görünce vazgeçip sepet/sipariş ayrımına karar verdim

Sipariş modeline tek `Order` varlığına dayanan modellerle geldim: ya "her Order
bir sepet satırı" (A) ya da "tek Order, çok kalemli sepet" (B); iki durumda da
RESERVED durumu sepeti, PAID ödenmişi temsil edecekti. Hangisine gideceğimi AI
ile tartışırken iki adayın ortak zayıflığını gördüm: ikisi de rezervasyonu
(canlı, kısa ömürlü) ile ödeme kaydını (donmuş, değişmez) aynı tabloda
karıştırıyordu. **Bu yüzden ikisinden de vazgeçip** üçüncü modele karar verdim:
`Basket`/`BasketItem` rezervasyonu, `Order`/`OrderItem` yalnızca ödeme anını
taşır. Asıl ekleme benimdi: **fiyat snapshot'ı sepete eklemede değil, ödeme
anında alınır** — bir kalem sepette beklerken kampanyası/fiyatı değişebilir ve
kullanıcı *ödediği* fiyattan sorumludur. A/B karşılaştırması bu ayrımı (snapshot
ne zaman alınmalı) görünmez kılıyordu; onu snapshot zamanlaması üzerinden açığa
çıkardım.

### 6. Cache-only fiyat teklifi önerisini fiyat garantisine karşı düzelttim

Sepet fiyatını GET sırasında hesaplayıp Redis'te sürümlü anahtarla cache'leme
önerisini tartıştım. `Basket.pricingRevision` kullanmanın eski cache sonucunun
okunmasını engellediği kısmını kabul ettim. Ancak yalnızca sürümlü cache'in 10
dakikalık fiyat garantisini sağladığı varsayımını reddettim: Redis kaydı
silinirse veya Redis yeniden başlarsa, canlı ürün/kampanya verisinden yeniden
hesaplanan tutar değişebilir. Bu karşı örnek, cache invalidasyonu ile fiyat
teklifinin kalıcılığının iki ayrı problem olduğunu gösterdi. Sonuç: `BasketQuote`
veritabanında kalıcı doğruluk kaynağı, Redis yalnızca okuma cache'i.

### 7. F6 zaman kaynağında Java saatini reddedip PostgreSQL'i tek otorite yaptım

İki sınırı karşılaştırdım: Java'nın `Instant.now()` ile cutoff üretip query'ye
timestamp göndermesi ve query'nin yalnızca timeout saniyesini alıp PostgreSQL
`CURRENT_TIMESTAMP` ile cutoff hesaplaması. Java seçeneği daha kolay
mock'lanıyordu; ancak beş pod ile DB arasındaki saat farkını domain kararına
taşıdığı için reddettim. Runtime `createdAt`, expiration cutoff'u ve ShedLock
zamanı için PostgreSQL tek otoritedir. Tek çağrıda tüm backlog'u tüketen
alternatifi de reddettim: en fazla 10 bağımsız batch × 500 satır,
transaction/kilit süresini sınırlı tutar.

---

## Doğruluğu nasıl teyit ettim

- **Kendi senaryolarımla test ettim:** Soyut önerileri (EAV, A/B modeli) kendi
  somut örneklerime (menşei indirimi, oversell durumu) uygulayıp tutup
  tutmadığını kontrol ettim.
- **Kritik davranışları teste bağladım:** F1 için "100 thread son 10 stoğa
  saldırırsa" senaryosu, koşullu atomic update'in doğruluğunu AI açıklamasına
  değil **yeşil teste** dayandırır. F5 (NATS kesintisinde olay kaybolmaz,
  duplicate fark edilir) ve F7 (<10sn + hata izolasyonu) aynı şekilde testle
  kanıtlanır.
- **Dağıtık iddiaları sınadım:** "ShedLock tek pod garantisi verir" gibi
  ifadeleri olduğu gibi kabul etmedim; best-effort olduğunu ve ikinci bir savunma
  katmanı (idempotent koşullu update) gerektiğini kararın içine yazdım.
- **Gerçek PostgreSQL'de doğruladım:** Migration zincirini PostgreSQL 16
  Testcontainers üzerinde kurup F6'nın 9/11 dakikalık sınırını, `SUM(quantity)`
  stok iadesini, 501 adaydan en eski 500'ün seçilmesini ve eşzamanlı çağrıda tek
  iadeyi test ettim. Koşullu update, partial unique index ve upsert davranışı
  H2'de doğrulanamayacağı için testler gerçek PostgreSQL'e karşı koşar.
- **Derleyiciyle doğruladım:** Paket taşıma ve refactor adımlarında değişikliği
  IDE'ye değil temiz Maven derlemesine dayandırdım; her eksik import'u derleyici
  hatasına göre düzelttim ve modül sınırının (yalnız `PricingEngine.calculate`
  görünür, bağımlılık yönü `nabiz-app → nabiz-pricing-engine`) bozulmadığını
  teyit ettim.

---

## Neyi AI'ya bırakmadım

Kod tabanının her satırından sorumlu olduğumu biliyorum. AI'yı mimari muhakemeyi
*hızlandırmak* ve alternatifleri *görünür kılmak* için kullandım; ama hangi
trade-off'u kabul edeceğime, hangi domain önceliğinin ağır basacağına ve nihai
tasarıma kendim karar verdim.

---

## API senaryo raporu otomasyonu

REST endpoint'lerinin pozitif ve negatif senaryolarla çağrılması, dinamik
kimliklerin yanıtlardan taşınması ve istek/yanıt kanıtlarının Markdown raporuna
yazılması için AI desteğiyle `scripts/api-scenario-report.sh` hazırlandı.
Mevcut DRAFT kural setini otomatik silme önerisi kullanıcı çalışmasını ezme
riski nedeniyle uygulanmadı; script böyle bir taslak gördüğünde mutasyondan
önce durur.

500 ürünlü gerçek HTTP koşusunda ürünlerin tamamı başarıyla yazıldığı halde
`processed_count` değerinin 472'ye gerilediği gözlendi. AI desteğiyle bunun bir
ürün hatası değil, her kalem transaction'ının aynı rapor satırına stale
`COUNT(*)` yazmasından doğan hot-row yarışı olduğu teşhis edildi. Çözümde ürün
başına progress update reddedildi; her 50 kalemde tek-koordinatör flush, finalde
kesin count ve heartbeat için `clock_timestamp()` seçildi. Davranış mock testine
ek olarak gerçek PostgreSQL'de 500 eşzamanlı kalemle sınandı.

API senaryo scripti daha sonra tek test giriş noktası olacak şekilde genişletildi.
Mevcut `test-report.sh` yeniden kullanılarak Maven testleri ikinci bir yerde
tanımlanmadı. Her koşu bir klasörde `MAIN_REPORT.md`, ayrıntılı
`MAVEN_TEST_REPORT.md` ve istek/yanıt kanıtlarını taşıyan `API_REPORT.md` üretir;
ana rapor bütün test sınıfı ve API senaryosu sonuçlarını özetleyip alt raporlara
bağlantı verir.
