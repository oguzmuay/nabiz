# LIMITATIONS.md

Bu doküman, bilinçli olarak **yapmadığım veya basitleştirdiğim** şeyleri ve
üretime giderken ne yapacağımı içerir. Amaç, sınırlarını bilen bir çözüm sunmak:
her madde bir eksiklik değil, kapsam ve efor bütçesine göre verilmiş bilinçli
bir karardır.

---

## 1. Ürünün genel stok yönetimi bu servisin sorumluluğunda değil

**Ne yaptım:** Bu serviste yarışılan tek otoriter sayaç, kampanyanın kendi stok
kovasıdır. Kovanın adedi kampanya oluşturulurken doğrudan belirlenir; ürünün
genel/fiziksel stoğu (depo giriş/çıkış, envanter mutabakatı, tedarik, sayım)
veri modelinde hiç yer almaz.

**Neden:** Ödevin odağı kampanya adedinin doğruluğu; genel envanter yönetimi
ayrı bir bounded context. Bu servise çekmek kapsamı gerçek gereksinimin çok
ötesine taşırdı.

**Üretimde:** Envanter ayrı bir Inventory servisi olurdu; kampanya kovasına
konan adet o servisten bir tahsis olarak alınır, iki context event tabanlı
(outbox/NATS) senkronize edilir ve aralarında eventual consistency kabul
edilirdi.

---

## 2. Olay yayını için polling relay kullandım, CDC değil

**Ne yaptım:** Transactional Outbox'ı polling relay ile boşaltıyorum
(`SELECT ... WHERE published_at IS NULL`).

**Neden:** Ödev ölçeğinde (tek servis, makul sipariş hacmi) polling fazlasıyla
yeterli ve ek altyapı gerektirmez. CDC (Debezium / logical decoding) düşük
gecikme sağlar ama Kafka Connect / WAL erişimi gibi ciddi işletme yükü getirir.

**Üretimde:** Yüksek hacim ve düşük gecikme gerekirse logical decoding tabanlı
CDC ile outbox'ı push modeline çevirir, polling gecikmesini ve DB üzerindeki
sürekli sorgu yükünü ortadan kaldırırdım.

---

## 3. Rapor ilerlemesi için canlı push (SSE/WebSocket) yerine polling

**Ne yaptım:** Asenkron rapor job'ının ilerlemesi DB'de `status` +
`processed_count`/`total_count` olarak tutulur; istemci `GET` ile poll eder.

**Neden:** Canlı push'un multi-node'da doğru biçimi, event'i tüm node'lara yayan
merkezî bir pub/sub gerektirir — job pod A'da çalışırken kullanıcının bağlantısı
pod B'ye düşebilir. Bu, tek başına "Benim eklemem"den büyük bir iş olurdu ve
efor bütçesini asıl backend derinliğinden (concurrency, outbox, coordination)
çalardı.

**Üretimde:** WebSocket + Redis pub/sub ile pod-agnostik push kurardım — daha
önce bir projede mesajları multi-node olarak ilgili node'a bu kalıpla ilettim.
Job'ın ürettiği ilerleme event'leri Redis kanalına yayılır, kullanıcının bağlı
olduğu node teslim eder.

---

## 4. Tüketici (consumer) tam bir servis değil, basit bir bileşen

**Ne yaptım:** F5'in tüketici tarafı, gördüğü `event_id`'leri
`processed_events` tablosunda tutup duplicate'i fark edip loglayan basit bir
listener (ödevin istediği kapsamda).

**Neden:** Ödev tam bir tüketici servisi beklemediğini açıkça belirtti;
idempotent tüketimin *yayın tarafındaki* garantisini (kararlı `event_id`)
göstermek yeterli.

**Üretimde:** Tüketici ayrı bir servis olur, kendi veritabanında dedup tablosu
tutar ve dedup penceresi (TTL'li kayıt ya da sıralı offset takibi) ölçeğe göre
tasarlanırdı.

---

## 5. F7 paralelliğinin gerçek sınırı connection pool ile hizalanmalı

**Ne yaptım:** Virtual thread fan-out ile 500 görevi açabiliyorum;
zenginleştirme bulkhead'i varsayılan 100, DB connection pool'u 20, item timeout
varsayılan 2 saniye. Bu değerlerin tamamı environment üzerinden
değiştirilebilir.

**Neden / sınır:** Virtual thread sayısı sınırsız açılabilir, ama zenginleştirme
adımı DB'ye/harici kaynağa gidiyorsa gerçek darboğaz bağlantı havuzudur. Bu
ödevde havuz boyutunu makul bir değere ayarladım; farklı yük profillerinde
yeniden ölçülmesi gerekir.

**Üretimde:** Zenginleştirme çağrısını harici bir servise taşır, oraya ayrı bir
rate limit / bulkhead (örn. Resilience4j) koyar ve connection pool boyutunu
gerçek yük altında ölçerek ayarlardım.

---

## 6. Kampanya : ürün ilişkisini tekil (bir kampanya = bir ürün) aldım

**Ne yaptım:** Senaryonun tanımına uyarak ("bir ürünün ... satışa çıkarılmış
hali") bir kampanyayı tek ürüne bağladım; bu, stok kovası mantığını (kampanya
1—1 kova) sade tutar ve satış yolunu tek hot row'da tutar.

**Neden:** Çok-ürünlü kampanya, tek serileşme noktası olan stok kovası modelini
dağıtır ve gereksinimlerin hiçbiri bunu istemiyor.

**Üretimde:** Çok-ürünlü kampanya gerekirse, her ürün-kampanya satırı kendi stok
kovasını taşıyan bir ara entity (`CampaignItem`) ile modellenir; F1 garantisi
yine kova başına korunurdu.

---

## 7. Güvenlik, kimlik doğrulama ve yetkilendirme yüzeysel (fullstack branch'i icin gecerli)

**Ne yaptım:** Ana teslimat kapsamında kimlik doğrulama ve yetkilendirme
uygulanmaz; security filter chain tüm isteklere `permitAll` uygular. Prod-grade
bir auth katmanı (kısa ömürlü token, secret vault, gateway doğrulaması, ince
taneli yetki, rate limiting) kapsam dışıdır.

**Neden:** Ödev doğruluk, eşzamanlılık ve dağıtık davranış üzerine odaklı; auth
altyapısı bu değerlendirme eksenlerini göstermiyor.

**Üretimde:** Backend'in kısa ömürlü, audience-sınırlı token üretmesini; gateway
seviyesinde JWT doğrulama ve yenileme, merkezi secret/session yönetimi, admin
uçları için rol-tabanlı yetki ve sipariş uçları için müşteri başına rate
limiting eklerdim.

---

## 8. Ürün maliyetini (`cost`) Product'ta tek değer olarak tuttum, batch bazında değil

**Ne yaptım:** F7 raporunun ihtiyaç duyduğu ürün maliyetini `Product.cost`
olarak tek bir değerde tuttum.

**Neden:** Basitlik. F7 gereksinimi ürün bazında satış özeti; tek maliyet
değeriyle bu karşılanıyor ve rapor mantığı sade kalıyor.

**Üretimde:** Maliyet parti (batch) bazında değişir — farklı zamanlarda, farklı
fiyatlarla gelen stoklar farklı maliyet taşır. Gerçek bir sistemde `cost`, ürün
üzerinde değil her `Stock` (parti) satırında yaşamalı ve rapor FIFO /
ağırlıklı-ortalama gibi bir maliyet-bazı yöntemiyle hesaplamalıdır. Stoğun
kampanya başına ayrı `Stock` satırlarında tutulması tasarımı buna doğal biçimde
bağlanır: bir ürün birden çok kampanyada satıldığı için birden çok `Stock`
satırına dağılır ve maliyet o satırlarda yaşayabilir.

---

## 9. Toplam indirim için üst sınır yok (F2)

**Ne yaptım:** Eşleşen bütün kurallar sırayla ve bileşik uygulanır; her kural
kendinden önceki ara tutarı kullanır. Nihai tutar sıfırın altına inemez, fakat
toplam indirim oranı için ayrıca `%80` gibi bir tavan konulmadı.

**Neden:** Böyle bir oran teknik bir varsayım değil, fiyatlandırma ve risk
politikasına ait bir business kararıdır. Gereksinimlerde onaylanmış bir sınır
olmadığı için keyfi bir değer kodlamak yerine bu riski bilinçli olarak görünür
bıraktım.

**Üretimde:** Kampanya marjı, satıcı sözleşmeleri, yasal kurallar ve kötüye
kullanım senaryoları ürün/finans ekipleriyle netleştirilmeden bu motoru canlıya
almazdım. Global ve gerekirse kategori/kampanya bazlı maksimum indirim, minimum
satış fiyatı, maliyet altına düşmeme ve kural exclusivity sınırlarını publish
doğrulamasına ve runtime güvenlik katmanına ekler; limit nedeniyle kırpılan
gerçek etkiyi adjustment audit'inde açıkça saklardım.
