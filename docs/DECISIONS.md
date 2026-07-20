# DECISIONS.md

Bu doküman, "Nabız" hızlı satış platformu için verdiğim tasarım kararlarını,
değerlendirdiğim alternatifleri ve kabul ettiğim trade-off'ları içerir.

## Yol Gösteren Tasarım İlkesi

Bu sistemde tekrar eden tek bir doğruluk ilkesi var: **eşzamanlılık altındaki
doğruluğu uygulama koduna değil, veritabanı kısıtına yaslamak.** Multi-pod bir
sistemde "önce oku-kontrol et, sonra yaz" kalıbı yarış koşuluna açıktır; bu yüzden
kritik garantileri atomik koşullu update'lere ve unique constraint'lere
devrediyorum. Bu ilke dört ayrı yerde aynı biçimde beliriyor:

- **F1 — stok düşümü:** `UPDATE ... WHERE remaining >= :q` (kampanya kovası üzerinde
  koşullu atomic update, tek hot row — bkz. Karar 6).
- **F6 — rezervasyon zaman aşımı:** `BasketItem` üzerinde
  `ACTIVE → EXPIRED` koşullu geçişi (idempotent) ve aynı transaction'da stok
  iadesi.
- **F7 — tetikleme:** `report_date` üzerinde partial unique index ("günde 1").
- **F7 — resumable yazım:** `(report_id, product_id)` unique + upsert.

Böylece koordinasyon mekanizmaları (ShedLock, leader election) yalnızca _olasılığı
düşürür_; doğruluğun kendisi her durumda DB kısıtıyla korunur. Kararların çoğu bu
ilkenin farklı gereksinimlere uygulanmış hali olarak okunabilir.

---

## Karar 1 — Stok, ayrı bir `Stock` entity'sinde tutulur (kampanyaya ait; ürünün kendi stoğu yoktur)

**Seçtiğim:** Bu serviste yarışılan tek stok, kampanyaya ayrılmış olandır; ürünün
genel/fiziksel stoğu bu servisin veri modelinde yer almaz (bkz. LIMITATIONS).
Kampanyanın stoğu, `Campaign` satırının bir alanı olarak değil, kendi başına bir
`Stock` entity'sinde tutulur (Campaign 1—1 Stock). Satış sırasında düşülen
(decrement) alan bu entity üzerindedir.

**Değerlendirdiğim alternatif:** Stok adedini doğrudan `Campaign` üzerinde bir
kolon olarak tutmak.

**Neden elediğim:** Sistemin iki zıt yük profili var — F1'de stok satırı en çok
_yazılan_ ve doğruluk-kritik satır (hot row), F4'te ise kampanya vitrini
(isim, fiyat, pencere) en çok _okunan_ ve cache'lenmek istenen veri. Stoğu
`Campaign` üzerinde tutsaydım en sıcak yazma alanı ile en çok okunan projeksiyon
aynı satırda olurdu. Ayrı entity, hot row'u izole eder: dar bir satır, temiz
kilitlenir, ve F3/F4 okuma yolları `Stock`'a hiç dokunmaz.

**Kabul ettiğim trade-off:** Fazladan bir tablo ve bir join. Karşılığında
okuma/yazma yollarının fiziksel ayrımını kazanıyorum.

---

## Karar 2 — Kampanya stoğu bağımsızdır, doğrudan belirlenir (A modeli) — B'den A'ya geçiş

Kampanya kendi stok kovasına sahiptir (Karar 1) ve satışta yarışılan tek şey bu
kovadır. Bu kovanın adedinin nereden geldiği konusunda iki modeli değerlendirdim
ve **tasarım sürecinde fikrimi değiştirdim.**

**Seçenek B — Tahsis-anı transfer (başta seçtiğim):** Başlangıçta ürünün genel bir
stoğu olduğunu varsaydım; kampanya oluşturulurken adet bu genel stoktan **tek
transaction içinde** debit edilip kampanya kovasına aktarılır (kaynaktan düş,
kampanyaya ekle), kampanya bitince kalan adet kaynağa geri döner (reconcile).

- (+) Ürünün gerçek stoğu her an dürüst kalır; kampanyalar arası oversell yapısal
  olarak engellenir.
- (−) Aynı fiziksel adet iki yerde izlenir; kampanya kapanışında reconcile
  gerektirir.

**Seçenek A — Bağımsız kova (sonunda geçtiğim):** Kampanya stoğu bir kaynaktan
transfer edilmez; kampanya oluşturulurken doğrudan belirlenen bağımsız bir
sayaçtır. Satış yalnızca bu kovaya dokunur.

- (+) Basit: transfer yok, reconcile yok, tek bir yerde tutulan tek sayaç.
- (+) Senaryonun tanımına birebir uyar: kampanya "kendine ayrılmış sınırlı bir
  stokla" çıkar — bu stok bağımsız bir tahsistir, bir kaynaktan çekme değil.
- (−) Ürünün genel stoğuyla mutabakat sağlamaz; ama bu servis ürünün genel stoğunu
  zaten izlemiyor (Karar 1, LIMITATIONS), dolayısıyla bu bir eksiklik değil.

**Neden B'den A'ya geçtim:** B modeli, ürünün bu servis tarafından izlenen bir
genel stoğu olduğu varsayımına dayanıyordu. Gereksinimleri yeniden okuyunca ürünün
kendi stoğunun bu servis için **önemli bir veri olmadığına** karar verdim —
yarışılan şey her zaman kampanyaya ayrılmış adettir. Ürün stoğu modelden çıkınca
B'nin transfer edeceği bir kaynak kalmıyor; transfer ve reconcile anlamsızlaşıyor.
Bu yüzden bağımsız kova (A) hem senaryonun literal okuması hem de kalan tek tutarlı
seçenek. A'ya geçmek modeli belirgin biçimde sadeleştirdi (bir tablo/ilişki ve bir
periyodik reconcile adımı ortadan kalktı).

**Kabul ettiğim trade-off:** Kampanyalar arası oversell'i yapısal olarak engelleyen
bir mekanizma (B'nin sağladığı) artık yok. Ama bu servis ürünün fiziksel stoğunu
zaten sahiplenmediği için bu bir kayıp değil; kampanya stoğu operasyonel bir
tahsis kararıdır ve o kadarını doğru koruyoruz (satışta eksiye düşmez).

---

## Karar 3 — (kaldırıldı: kampanya kapanışında kaynak stoğa reconcile)

Bu karar, B modelinde (Karar 2) kampanya bitince kalan stoğun kaynak stoğa geri
transfer edilmesini tanımlıyordu. A modeline geçişle (Karar 2) transfer edilecek
bir kaynak stok kalmadığı için reconcile anlamsızlaştı ve bu karar kaldırıldı.
Kampanya kapanışında kalan stok artık yalnızca kullanılmadan kalır. Tek stok-iade
senaryosu, sipariş iptalinde stoğun kampanya kovasına geri verilmesidir (F6,
Karar 9). Numara, kararların evrimini izlenebilir kılmak için bilinçli olarak
boş bırakılmıştır.

---

## Karar 4 — Fiyat, satış anında `OrderItem`'a snapshot'lanır

**Seçtiğim:** Bir kalem satıldığında, satış anını belirleyen değerler `OrderItem`
üzerine yazılır. Fiyat artık mutlak tutulmuyor; `basePrice` + indirim mekaniğinden
türetiliyor (Karar 13), bu yüzden tek bir "kampanya fiyatı" alanı geçmişi yeniden
üretmeye yetmez. Snapshot beş alanı dondurur: `basePrice` (ürünün o anki referans
fiyatı), `campaignType` + `discountValue` (fiyatı üreten girdiler), `campaignPrice`
(F2 öncesi çözülmüş kampanya fiyatı — kullanıcının gördüğü indirimli etiket) ve
`campaignName`. Bunların yanında `unitPrice`, kalem-bazlı F2 etkileri sonrası
ödenen efektif birim fiyattır. Sepet-geneli etkiler kalemlere dağıtılmaz;
`OrderAdjustment` kayıtlarına ayrıca snapshot'lanır. `Order.totalAmount`, kalem
toplamları ile bu adjustment'ların sonucudur. Geçmiş siparişlerin tutarı,
kampanya/ürün ya da indirim kuralı sonradan değişse veya kampanya bitse bile bu
snapshot'tan okunur.

**Değerlendirdiğim alternatif:** F3 listelemede tutarı, kalemin bağlı olduğu
kampanyanın canlı fiyatından okumak.

**Neden elediğim:** Kampanya fiyatı değişebilir ve kampanya sona erebilir. Canlı
fiyattan okusaydım geçmiş siparişlerin tutarı zamanla "kayardı" — bu hem yanlış
hem F3'ün geçmişi olduğu gibi göstermesi beklentisine aykırı.

**Kabul ettiğim trade-off:** Fiyat verisi belirgin biçimde denormalize oluyor — hem
girdiler (`basePrice`, `discountValue`) hem çözülmüş sonuç (`campaignPrice`) kalemde
tekrar tutuluyor. `campaignPrice` teknik olarak diğer girdilerden yeniden
hesaplanabilir; yine de ayrıca donduruyorum ki sonradan yuvarlama kuralı ya da indirim
mantığı değişse bile kullanıcının o an gördüğü sayı korunsun. Bu, geçmişin
değişmezliği için kabul ettiğim bilinçli bir tekrardır.

Sepet-geneli indirimleri `OrderItem.unitPrice` değerlerine oransal dağıtmayı
eledim. Dağıtım, özellikle kuruş yuvarlamasında keyfi residual kararları üretirdi
ve "segment indirimi ne kadardı?" bilgisini gizlerdi. Ayrı `OrderAdjustment`
kayıtlarının maliyetini açık fiyat açıklaması karşılığında kabul ediyorum; kısmi
iade gelirse adjustment'ın iade kalemlerine nasıl dağıtılacağı ayrıca
kararlaştırılmalıdır.

---

## Karar 5 — Fiyatlandırma esnekliği: EAV/metadata değil, tipli alanlar + Strategy mimarisi (F2)

F2, "mevcut kodu değiştirmeden yeni kural eklenebilsin" istiyor. Bunu iki farklı
yerden çözebilirdim — veri modelini esnetmek, ya da kural mimarisini esnetmek:

**Seçenek A — Esnek veri modeli (EAV):** Ürüne keyfi alan eklemeye izin veren bir
`ProductMetadata` (EAV) tablosu kurup kuralları bu esnek alanlar üzerinden
işletmek.

- (+) Ürüne, koda dokunmadan tamamen yeni nitelikler eklenebilir.
- (−) Tip güvenliği yok; sorgu ve index'leme zor ve pahalı.
- (−) F2'nin asıl istediğini karşılamıyor: F2 _kuralın_ eklenebilmesini istiyor,
  verinin şeklinin runtime'da değişmesini değil.
- (−) Hiçbir gereksinim ürün başına keyfi alan talep etmiyor — istenmeyen bir
  genellik.

**Seçenek B — Genişletilebilir kural mimarisi (Strategy):** Eşleşme davranışları
`PricingCondition`, fiyat değişiklikleri `PricingEffect` implementasyonlarıdır.
Spring bu tipli katalogları keşfeder; admin katalogdan koşulları ve tek bir etkiyi
seçerek çalışma zamanında **kural tanımları** oluşturur. Yeni bir kural tanımı
deployment gerektirmez; sistemin henüz bilmediği yeni bir koşul veya etki türü ise
yeni sınıf olarak eklenir ve mevcut hesaplama servisine dokunulmaz (Open/Closed).
Koşulların ihtiyaç duyduğu nitelikler
(`Product.originCountry`, `Product.category`, `AppUser` segmentleri, `Campaign.type`)
**tipli, birinci-sınıf alanlar** olarak tutulur.

- (+) F2'yi iki seviyede karşılar: admin mevcut koşul/etki tiplerinden koda
  dokunmadan yeni kural tanımı ekler; geliştirici yeni davranış türünü mevcut
  servise dokunmadan yeni Strategy olarak ekler.
- (+) Tipli alanlar sayesinde kurallar okunabilir, sorgulanabilir, test edilebilir.
- (+) "Değişime açık / değiştirmeye kapalı" ilkesini asıl sınandığı yerde
  (sınıf sorumlulukları ve bağımlılık yönleri) gösterir.
- (−) Kuralın bakacağı her yeni nitelik için `Product`'a tipli bir kolon eklemek
  gerekir; tamamen dinamik alan eklenemez.

**Seçtiğim: B.** F2'nin istediği esneklik üç ayrı kavramla sağlanır: geliştiricinin
kodladığı **koşul tipi**, geliştiricinin kodladığı **etki tipi** ve adminin bunları
birleştirerek oluşturduğu **kural tanımı**. Örneğin `CategoryCondition(ELECTRONICS)`
ile `PercentageDiscount(10)` birlikte "ELECTRONICS kategorisine %10" tanımını
oluşturur. Tamamen yeni bir eşleşme veya fiyat değişikliği türü kod ve deployment
gerektirir; mevcut katalogdan yeni politika üretmek gerektirmez. Bu sınır, adminin
keyfi kod/DSL çalıştırması yerine doğrulanabilir ve tipli bir katalog kullanmasını
sağlar.

"Menşei CN olan ürünlere %50" gibi yeni bir koşul için ihtiyacım olan tek şey
`Product.originCountry` adında tipli bir alan ve bunu okuyan bir condition
implementasyonudur; bunun için EAV'nin maliyetini ödemeye gerek yok. Extensibility'yi
veri modelinde değil, koşul/etki katalogları ve kalıcı kural tanımları ayrımında
çözmek daha doğru katmanda çözmektir.

**Kabul ettiğim trade-off:** Kuralın bakacağı her yeni nitelik için tipli modele ve
gerekirse yeni bir condition/effect implementasyonuna ihtiyaç vardır; admin tamamen
yeni davranış veya veri şekli icat edemez. Bu sınırsız runtime esnekliğini tip
güvenliği, doğrulanabilir parametreler ve güvenli çalıştırma karşılığında bilinçli
olarak feda ediyorum.

> **Koşul bağlamı — üç kaynaktan beslenir:** Koşullar tek bir varlığa değil, üç
> girdiye bakabilir: sepet (ürünler ve nitelikleri), müşteri profili ve kampanya.
> Bu girdiler tek bir `PricingContext` snapshot'ında taşınır.
> `customerProfile`, müşterinin segment kümesini (`Set<Segment>` — çok-değerli,
> bkz. Karar 12) **ve** ham metrik/tercih sinyallerini (`preferredCategoryId`,
> `preferredSellerId`, iptal/iade sayaçları) taşır; kural hangi eksene bakıyorsa
> onu okur. Örnekler: "menşei CN olan ürünlere %50" (ürüne bakar), "`PREMIUM`
> segmentine +%10" (müşteri segmentine bakar), "tercih edilen kategoride kampanya
> varsa +indirim" (müşteri tercihi × sepet). Segment çok-değerli olduğu için bir
> müşteri birden çok segment kuralına uyabilir; kuralların üst üste binmesi
> (kompozisyon: topla / en iyisini al / çarp) F2'nin ayrı bir kural-kompozisyon
> kararıdır.

Bu iki genişleme iddiası ayrı ayrı testlenmelidir: yeni bir condition/effect
implementasyonunun `PricingService`'e dokunmadan kataloğa girmesi ve adminin kalıcı
bir kural tanımı eklediğinde zincirin deployment olmadan değişmesi.

### Karar 5 — İmplementasyonla netleşen alt-kararlar

**5a. Kurallar entity'lere değil, salt-okunur bir snapshot'a bağımlıdır.** Koşul
ve etki implementasyonları JPA entity'lerini değil, fiyatlandırma anında kurulan `PricingContext`
record'unu (müşteri segmenti + kalem listesi) okur.

- **Değerlendirdiğim alternatif:** kurallara doğrudan `Order`/`AppUser`/`Campaign`
  entity'lerini geçmek.
- **Neden elediğim:** kurallar entity'lere bağlanırsa (1) her kural testi
  persistence katmanını sürüklemek zorunda kalır, (2) entity'de yapılan her
  değişiklik kural katmanına sızar, (3) kuralın lazy-loading tetikleyip N+1 üretme
  riski doğar.
- **Kabul ettiğim trade-off:** sipariş akışında entity → context çeviren küçük bir
  mapper taşıyorum; bu bilinçli bir dolaylılık.

**5b. Kural sıralama sözleşmesi: kalem-bazlı kurallar önce, sepet-geneli kurallar
sonra.** Ürün, kategori veya kampanya koşulu taşıyan tanımlar ilk fazda eşleşen
kalemlerin ara tutarını değiştirir. Yalnızca kullanıcı/segment koşulu taşıyan
tanımlar ikinci fazda sepetin kalan `runningTotal` değeri üzerinden çalışır. Admin
her fazın içindeki önceliği düzenleyebilir; fakat sepet-geneli bir kuralı kalem-bazlı
fazın önüne taşıyamaz.
Birden fazla kural eşleştiğinde zincir ilk eşleşmede durmaz; eşleşen kuralların
tamamı uygulanır.

Her kural, kendinden önceki kuralın ürettiği ara tutarı girdi alır. Örneğin
1000 TL sepete önce 200 TL sabit indirim, ardından %10 indirim uygulanırsa ikinci
kural 1000 TL üzerinden 100 TL değil, 800 TL üzerinden 80 TL indirir; sonuç
720 TL'dir.

Etki alanı koşul bileşimine göre belirlenir: ürün/kategori/kampanya koşulu olan
tanım yalnızca eşleşen kalemlerin ara tutarını değiştirir; yalnızca segment koşulu
olan tanım sepetin o anki tamamını etkiler. Örneğin 1000 TL'lik ELECTRONICS kalemi ve 100
TL'lik kahve bulunan sepette ELECTRONICS %10 kuralı yalnızca 100 TL indirim üretir;
kahve bu koşul üzerinden indirim almaz.

- **Değerlendirdiğim alternatif:** tüm kuralları `baseTotal` üzerinden paralel
  hesaplamak.
- **Neden elediğim:** paralel modelde indirimler toplamı base'i aşabilir ve "VIP
  indirimi neye uygulandı?" sorusunun cevabı belirsizleşir; bileşik model hem
  deterministik hem iş tarafına anlatılabilir.
- **Kabul ettiğim trade-off:** Adminin global serbest sıralama gücünü kısıtlıyorum.
  Karşılığında sepet-geneli indirimi kalemlere dağıtma kuralı tanımlamadan sonraki
  bir kalem kuralının hangi tutarı okuyacağı deterministik kalıyor.

**5c. Sonuç izlenebilirdir ve negatife kırpılır.** Hesaplayıcı yalnızca nihai
tutarı değil, uygulanan her kuralın adını ve işaretli etkisini içeren bir
`PricingResult` döner ("bu sipariş neden 722 TL?" sorusunun cevabı). Zincir sonunda
tutar hiçbir koşulda negatif olamaz, sıfıra kırpılır — agresif kural
kombinasyonlarına karşı yapısal güvence. Nihai tutar, Karar 4'teki snapshot
ilkesiyle tutarlı olarak `Order.totalAmount`'a yazılır ve F1'in stok düşümü +
F5'in outbox insert'iyle **aynı DB transaction'ında** commit edilir.

**5d. Sepet değiştiğinde bütün aktif sepet yeniden fiyatlandırılır.** Yeni bir
kalem eklendiğinde hesaplama yalnızca o kalem üzerinde çalışmaz. Güncel kullanıcı
profili ve bütün ACTIVE sepet kalemlerinden yeni bir `PricingContext` kurulur;
kural zinciri baştan çalıştırılır ve sepetin fiyatlandırma sonucu yenilenir. Böylece
yeni kalemin kategori/kampanya koşulu, segment indiriminin tabanı veya gelecekteki
adet/eşik kuralları mevcut kalemleri de doğru biçimde etkileyebilir.

**5e. Hesaplanan fiyat rezervasyon penceresi boyunca sabittir.** Admin bir kuralı
değiştirse bile mevcut sepet, başka bir sepet değişikliği olmadan ödeme yaparsa
kullanıcıya gösterilen fiyatı korur. Sepete yeni kalem eklemek gibi bir değişiklik
ise mevcut fiyat teklifini geçersiz kılar; bütün sepet o anda güncel kural sürümüyle
yeniden fiyatlandırılır. Böylece admin değişikliği ödeme anında kullanıcıya sessiz
bir fiyat artışı olarak yansımaz. Teklifin ömrü mevcut 10 dakikalık rezervasyon
penceresiyle sınırlıdır.

**5f. Fiyat cache'i silmeyle değil, sepet revizyonuyla geçersizleştirilir.**
`Basket.pricingRevision`, fiyatı etkileyen her sepet değişikliğinde artırılır.
Cache anahtarı `basketId + pricingRevision + ruleSetVersion` bileşimidir; eski
anahtarı dağıtık biçimde silmek doğruluğun parçası değildir ve erişilemeyen kayıt
TTL ile temizlenir. Kalem ekleme revizyonu kendi transaction'ında artırır. F6 da
süresi dolan kalemleri `EXPIRED` yaparken etkilenen sepetlerin revizyonunu aynı
DB transaction'ında artırır. GET yalnızca güncel revizyon anahtarını kullanır;
ödeme de DB'deki revizyonu doğrulamadan cache sonucuna güvenmez.

Bu model, beş pod arasında cache invalidation mesajı kaybolması yarışını ortadan
kaldırır. Kabul edilen maliyet her fiyat okumasında hafif bir basket metadata
okuması ve eski revizyon anahtarlarının TTL sonuna kadar Redis'te kalmasıdır.

**5g. Fiyat teklifinin doğruluk kaynağı DB, Redis yalnızca okuma cache'idir.**
Hesaplanan `BasketQuote`, üretildiği `pricingRevision` ve kural sürümüyle birlikte
kalıcılaştırılır. Normal GET yeniden hesaplama yapmaz; güncel revizyona ait teklifi
DB'den veya cache'den döndürür. Cache kaybı ya da Redis restart fiyatı canlı
girdilerden yeniden üretip değiştiremez. Yeni kalem ekleme bütün sepeti hesaplayıp
yeni teklifi kendi transaction'ında yazar. F6 ise expiry batch'inde kural motorunu
çalıştırmaz; etkilenen sepetin revizyonunu artırır. Sonraki GET veya ödeme, ACTIVE
kalemlerden güncel revizyonun teklifini bir kez üretip kalıcılaştırır.

Cache-only alternatifini eledim: Redis kaybında aynı basket revision için ürün,
kampanya veya kural girdileri değişmiş olabilir ve yeniden hesaplama kullanıcıya
garanti edilen fiyatı bozabilir. Kabul edilen trade-off, türetilmiş bir sonuç için
ek DB kaydı ve expiry sonrasındaki ilk okumada hesaplama maliyetidir.

**5h. Admin değişiklikleri taslakta hazırlanır ve atomik olarak yayınlanır.**
Admin aktif kural satırlarını yerinde değiştirmez. Değişiklikler `DRAFT` bir kural
setinde hazırlanır; publish işlemi bütün zinciri tek transaction'da yeni ve
değişmez bir sürüm olarak `ACTIVE` yapar. Yeni veya yeniden fiyatlandırılan sepetler
yalnızca bütünüyle yayınlanmış son sürümü kullanır. Mevcut `BasketQuote`, referans
verdiği eski sürüm ve hesaplanmış fiyatla rezervasyon süresince devam eder.

Her kaydetmenin anında canlıya çıktığı alternatifi eledim: admin birden fazla kuralı
düzenlerken kullanıcılar zincirin geçici ve yarım halini görebilirdi. Eski sürümleri
saklamanın maliyetini, fiyatın hangi kurallarla oluştuğunu açıklayabilmek ve aktif
zinciri atomik değiştirmek karşılığında kabul ediyorum.

İlk admin arayüzü ortak bir çalışma alanıdır; aynı anda tek global `DRAFT` bulunur.
Bu garanti, iki pod'un eşzamanlı taslak oluşturmasında da korunması için partial
unique index ile DB'dedir. Çok-adminli bağımsız değişiklik dalları ve merge davranışı
bilinçli olarak kapsam dışıdır; bunlar gerekirse taslağa sahiplik/branch kavramı
eklenerek ayrıca modellenir.

**5i. Kural tanımı koşullar ile etkiyi ayırır; boolean dil bilinçli olarak
sınırlıdır.** Admin bir kural tanımında bir veya daha fazla tipli koşulu tek bir
etkiyle birleştirir. Farklı koşul boyutları AND'dir; aynı boyutta seçilen değerler
IN/OR anlamına gelir. Örneğin `segment IN (PREMIUM)` AND `category IN
(ELECTRONICS)` koşulları `PercentageDiscount(10)` etkisini yalnızca eşleşen
elektronik kalemlere uygular. Yalnızca segment koşulu taşıyan tanım ise sepet-geneli
fazda çalışır.

Serbest iç içe AND/OR ağacı veya script/DSL desteklenmez. OR ihtiyacının aynı
boyuttaki değer listeleriyle sınırlanması bazı ileri politikaları ifade edemez;
karşılığında admin girdisi tipli doğrulanır, değerlendirme deterministik kalır ve
keyfi kod çalıştırma yüzeyi oluşmaz. Yeni koşul ya da etki davranışı mevcut
hesaplama servisini değiştirmeden yeni Strategy implementasyonuyla kataloğa eklenir.

**5j. Aynı anda tek global kural seti sürümü aktiftir.** Kural tanımlarının kendi
segment, kampanya, kategori ve ürün koşulları hedeflemeyi zaten sağlar. Bu nedenle
ilk kapsamta farklı zincirler arasında ayrıca seçim ve kompozisyon yapılmaz.
Publish transaction'ı önceki sürümü geçmişe alıp yeni sürümü aktifler; DB kısıtı
aynı anda birden fazla `ACTIVE` sürüm oluşmasını engeller. Eski sürümler mevcut
`BasketQuote` referansları ve audit için saklanır.

Kabul edilen trade-off; ülke, satış kanalı veya tenant başına bağımsız zincir
çalıştırılamamasıdır. Böyle bir ihtiyaç geldiğinde global setin üzerine açık bir
scope/seçim boyutu eklenir; bugünden zincirler-arası öncelik mekanizması kurulmaz.

**5k. Kural seti publish'te doğrulanır; runtime fiyatlandırma fail-closed'dur.**
Bilinmeyen koşul/etki tipi, tipin sözleşmesine uymayan parametre, yüzde için 0–100
dışı değer, negatif sabit indirim, bulunmayan domain referansı veya geçersiz faz/sıra
içeren taslak yayınlanamaz. Buna rağmen bir condition/effect runtime'da exception
üretirse kural sessizce atlanmaz; yeniden fiyatlandırma bütünüyle başarısız olur.

Yeni kalem ekleme fiyatlandırmayla aynı transaction'da olduğu için hata stok
rezervasyonunu ve kalem insert'ini rollback eder. Ödeme geçerli bir teklif olmadan
ilerlemez. Sepeti değişmemiş kullanıcının daha önce üretilmiş geçerli `BasketQuote`'u
ise yeni sürümdeki hatadan etkilenmez. Kabul edilen trade-off kullanılabilirliktir:
tek hatalı kural yeni fiyatlandırmaları durdurabilir; karşılığında müşteri bir kural
sessizce atlandığı için açıklanamayan veya beklenmeyen bir tutarla ücretlendirilmez.

**5l. Sepet-geneli indirim kalemlere dağıtılmaz.** Kalem hedefli bir tanım yalnızca
eşleşen kalemin ara tutarını değiştirir. Yalnızca kullanıcı/segment koşulu taşıyan
sepet-geneli tanım ise `BasketQuoteAdjustment` olarak ayrı saklanır; kalemlerin
birim fiyatlarına paylaştırılmaz. Ödemede aynı kırılım `OrderAdjustment` olarak
snapshot'lanır ve `Order.totalAmount`, kalem toplamları eksi sepet adjustment'larıdır.

Bu seçim oransal dağıtım ve kuruş residual belirsizliğini önler. Kabul edilen
trade-off, gelecekte kısmi iade desteklenirse sepet adjustment'ının iade edilen
kalemlerle ilişkisinin ayrıca tanımlanması gereğidir.

---

## Karar 6 — F1 eşzamanlılığı: koşullu atomic update (pessimistic/optimistic lock değil)

Stok asla eksiye düşmemeli, aynı adet iki kişiye satılmamalı ve bu garanti
instance sayısından bağımsız olmalı. Üç yol değerlendirdim:

**Seçenek A — Optimistic lock (version + retry):** `@Version` alanı, çakışmada
`OptimisticLockException`, sonra retry.

- (+) Düşük çakışmalı yüklerde çok verimli, kilit yok.
- (−) Flash-sale profilinde felaket: son adetlerde çakışma olasılığı ~%100'e
  yaklaşır, bu da neredeyse her isteğin retry'a düşmesi (retry fırtınası) ve
  gereksiz DB yükü demektir.

**Seçenek B — Pessimistic lock (`SELECT ... FOR UPDATE`):** Satırı oku, kilitle,
kontrol et, düş.

- (+) Doğru; çakışan istekler serileşir.
- (−) İki DB round-trip (SELECT + UPDATE) ve açık bir kilit tutma süresi. Yoğun
  ana kampanya anında hot row üzerinde uzun bir bekleme kuyruğu oluşur.

**Seçenek C — Koşullu atomic update:**
`UPDATE stock SET remaining = remaining - :q WHERE id = :id AND remaining >= :q`,
ardından affected-rows kontrolü (0 → stok yetmedi).

- (+) Tek DB round-trip; doğruluk `WHERE remaining >= :q` koşuluyla veritabanının
  satır kilidine bırakılır, uygulama seviyesinde kilit ya da retry döngüsü yok.
- (+) Flash-sale profiline en uygun: çakışma yüksekken bile retry fırtınası yok,
  açık bekleme kuyruğu yok.
- (−) "Kaç kişi başarısız oldu" gibi zengin hata bilgisi vermez; yalnızca
  başarılı/başarısız ayrımı verir (bu senaryo için yeterli).

**Seçtiğim: C.** Yarışılan şeyin hız değil doğruluk olduğu ve son adetlerde
çakışmanın neredeyse kesin olduğu bir profilde, koşullu atomic update hem tek
round-trip'lik verimi hem de veritabanı satır kilidine dayanan kesin doğruluğu
birlikte veriyor. Optimistic'in retry fırtınası ve pessimistic'in bekleme
kuyruğu, tam da en yoğun anda devreye girer.

**Kabul ettiğim trade-off:** Başarısız denemeler için ayrıntılı sebep bilgisi
üretmiyorum ve tek kaydı kilitleyen yapı, tek satır üzerinde teorik throughput
tavanını DB'nin o satırdaki serileşmesine bağlıyor. Bu senaryoda istenen zaten
budur: kampanya başına tek serileşme noktası = doğruluk garantisi.

### İkinci katman: `CHECK (remaining >= 0)` — koşullu update'in altına invariant

Koşullu update `remaining`'i zaten eksiye düşürmez; yine de `stock` tablosuna
`CHECK (remaining >= 0)` koyuyorum. İkisi **farklı iş yapar, biri diğerinin yerine
geçmez:**

- **Koşullu update = kontrol akışı.** `WHERE remaining >= :q` kararı verir:
  rezervasyon başarılı mı, yoksa `affected == 0` ile temiz "stok yetmedi" mi.
  Oversell'i bir _iş sonucuna_ çevirir (exception değil).
- **CHECK = invariant backstop.** `remaining`'in negatif olamayacağını **hangi kod
  yazarsa yazsın** garanti eder. `WHERE` koşulunu unutan naif bir update, F6 stok
  iadesindeki bir hesap hatası ya da elle DB müdahalesi sessizce oversell yapamaz;
  DB transaction'ı abort eder.

Neden ikisi birden: yalnızca CHECK'e dayansaydım her oversell denemesi bir
constraint-violation exception'ına dönerdi (çirkin, ve "stok bitti"yi temiz
ayıramazdım). Yalnızca koşullu update'e dayansaydım gelecekte dikkatsiz bir yazım
yolu oversell'i geri getirebilirdi. Kontrol akışını koşullu update'e,
ihlal-edilemez garantiyi CHECK'e veriyorum — "doğruluğu DB kısıtına yasla"
ilkesinin iki katmanlı hali (F6'daki koşullu iptal + idempotency ikilisiyle aynı
desen). Kısıt ayrı bir migration'da eklenir (V1 baseline'ı değiştirmeden — Flyway
uygulanmış migration'ı düzenlemez).

### Satış yolu tek sayaca dokunur (tek kova)

Kampanya kendi stok kovasına sahiptir (Karar 2, A modeli) ve satın almada
yarışılan tek şey bu kovadır. Bu kova kampanya oluşturmada doğrudan belirlenir;
ürünün genel stoğu bu serviste yoktur (Karar 1). Dolayısıyla satın alma tek bir
koşullu atomic update'tir:

```
UPDATE campaign_stock SET remaining = remaining - :q WHERE id = :id AND remaining >= :q
```

Tek hot row, tek round-trip, affected-rows kontrolü (0 → stok yetmedi). **Birden
çok sayaç yok, dolayısıyla kilit sıralaması / deadlock problemi yok.** Bir
siparişin birden çok kalemi olsa bile her kalem kendi kampanya kovasına dokunur;
aynı kovaya eşzamanlı erişim DB satır kilidiyle serileşir, farklı kovalar
birbirini etkilemez.

### Eşzamanlılık testi

F1 testi (100 thread son N stoğa aynı anda saldırır) şunu doğrular: kampanya stok
kovası hiçbir zaman eksiye düşmez, başarılı sipariş sayısı tam olarak başlangıç
stoğu kadardır (ne fazla ne eksik), ve fazladan gelen istekler temiz biçimde
"stok yetersiz" ile reddedilir. Doğruluk AI açıklamasına değil, yeşil teste
dayanır.

---

## Karar 6a — F3 sipariş listeleme: düz DTO projeksiyonu + uygulama katmanında gruplama

**Seçtiğim:** `GET /orders?customerId=` için sipariş, kalem, ürün ve kampanya
alanlarını tek JPQL sorgusunda düz bir interface projeksiyonuna alıyorum. Satırları
`OrderService`, sorgunun deterministik sırasını koruyarak sipariş bazında iç içe
response DTO'larına grupluyor. Persistence entity'leri REST interface'ine çıkmıyor.

**Elediğim alternatifler:** Collection `JOIN FETCH` entity ağacını tek sorguda
yükleyebilirdi, fakat entity tekrarlarını, persistence durumunu ve lazy ilişki
bilgisini okuma interface'ine taşırdı. `@EntityGraph` aynı geniş entity ağacını
daha örtük kurar. `@BatchSize` ise sorgu sayısını azaltır ama sipariş sayısından
tam bağımsız tek-statement garantisi vermez.

**Kabul ettiğim trade-off:** Düz satırlar uygulamada gruplanır ve aynı sipariş
alanları her kalem satırında JDBC üzerinden tekrar taşınır. Buna karşılık sorgu
sayısı sabittir, response alanları açıkça seçilir ve geçmiş kampanya adı/fiyatı
`OrderItem` snapshot'ından okunur.

**Kanıt:** `OrderListingQueryCountPostgresTest`, N ve 2N sipariş için Hibernate
`prepareStatementCount` değerini ayrı ayrı **1** olarak assert eder. Opsiyonel
`OrderListingSeedPerformancePostgresTest`, 500 ürün / 5.000 kullanıcı / 50.000
siparişlik seed üzerinde 20 ısınma sonrası 200 örnek ölçer. 20 Temmuz 2026 yerel
Testcontainers/PostgreSQL 16 koşusunda servis modülü p95 sonucu **25.865 ms** oldu
(`<200 ms`). Çalıştırma:

```bash
./mvnw -pl nabiz-app -am test -Dapi.version=1.44 -Dnabiz.performance=true \
  -Dtest=OrderListingSeedPerformancePostgresTest -Dsurefire.failIfNoSpecifiedTests=false
```

Çalışan Compose endpoint'inin HTTP + security + JSON maliyetini ayrıca ölçmek için
`scripts/benchmark-orders.sh` aynı 20/200 ve nearest-rank p95 yöntemini kullanır.

---

## Karar 7 — F4 vitrin cache'i: dağıtık cache (Redis), local cache değil

`GET /campaigns/active` çok sık okunur, verisi nadiren değişir; ancak stok
bitince "tükendi" durumu 5 sn içinde vitrine yansımalı. Sistem 5 pod olarak
çalışıyor.

**Seçenek A — Pod-içi local cache (Caffeine vb.):** Her pod kendi in-memory
kopyasını tutar.

- (+) En hızlı okuma, ağ maliyeti yok.
- (−) Her pod'un ayrı kopyası olur; bir pod stok tükenişini invalide etse
  diğer 4 pod bayat kalır. F4'ün "5 sn içinde tükendi görünsün" kısıtı çok-pod'da
  tutarlı invalidasyon olmadan garanti edilemez.

**Seçenek B — Dağıtık cache (Redis):** Tüm pod'lar aynı cache'i paylaşır.

- (+) Tek tutarlılık noktası; stok bitince invalidasyon (ya da kısa TTL) tüm
  pod'lar için aynı anda geçerli olur, F4'ün 5 sn kısıtı sağlanır.
- (+) Aynı altyapı ileride başka paylaşımlı cache ihtiyaçlarını da karşılar.
- (−) Ekstra bir bağımlılık (compose'da Redis) ve her okumada ağ round-trip'i.

**Seçtiğim: B.** Çok-pod'da F4'ün tutarlılık kısıtı local cache ile yapısal
olarak sağlanamıyor; dağıtık cache zorunlu. "Tükendi" yansımasını, stok sıfırı
geçince cache invalidasyonu + kısa TTL ile 5 sn bütçesinin altında tutuyorum.

**Kabul ettiğim trade-off:** Bir altyapı bağımlılığı (Redis) ve okuma başına ağ
gecikmesi ekliyorum. Redis yalnızca cache rolündedir; kritik doğruluk garantileri
(F1 stok, F6 koordinasyon) Redis'e bağlı değildir, dolayısıyla Redis çökerse
cache degrade olur (F4 geçici bayatlar) ama satış doğruluğu ve koordinasyon
etkilenmez — bilinçli bir fault-domain ayrımı.

---

## Karar 8 — F5 olay yayını: Transactional Outbox + polling relay + idempotent tüketim

"DB'ye yazılmış ama yayınlanmamış (veya tersi) sipariş olmamalı" kısıtı, DB ve
NATS'e ayrı ayrı yazmanın (dual-write) atomik olamamasından kaynaklanan bir
tutarlılık problemidir.

**Değerlendirdiğim naif yol:** Önce DB commit, sonra NATS publish (ya da tersi).
İki işlem arasında process çökerse ya yayınlanmamış sipariş ya da hayalet olay
kalır. Reddedildi — tam da kısıtın yasakladığı durum.

**Seçtiğim — Transactional Outbox:**

- Sipariş yazılırken **aynı DB transaction'ında** bir `outbox` tablosuna olay
  satırı da INSERT edilir (Order + OrderItem + stok düşümü + outbox → tek commit).
  Ya hepsi olur ya hiçbiri; artık tek sisteme (DB) yazıldığı için dual-write
  ortadan kalkar.
- Ayrı bir **relay**, `published_at IS NULL` satırlarını okuyup NATS'e basar,
  başarınca işaretler. NATS erişilemezse satır outbox'ta kaldığı için relay
  retry eder, olay kaybolmaz.

**Relay tetikleme — seçtiğim: polling** (`SELECT ... WHERE published_at IS NULL
ORDER BY id LIMIT n`). Bu ödevin ölçeğinde fazlasıyla yeterli. Alternatif olan
CDC / logical decoding (Debezium) düşük gecikme sağlar ama ciddi altyapı ister —
LIMITATIONS'a taşındı.

**Duplicate yayın ve idempotency:** Outbox relay yapısı **at-least-once**'tır
(relay NATS'e bastıktan sonra işaretlemeden önce çökerse aynı olay tekrar
basılır). Bu kaçınılmazdır; "exactly-once publish" mümkün değildir. Yayın
tarafındaki çözümüm: her olaya **kararlı bir `event_id`** (outbox PK'sı) koyup
NATS mesajında taşımak. Böylece tüketici deduplication yapabilir. Ödevin
istediği basit tüketici, gördüğü `event_id`'leri bir `processed_events`
tablosunda tutar; tekrar gelen olayı fark edip loglar ve atlar. Tüketici, aynı
uygulama içinde bir listener bileşenidir (ayrı servis LIMITATIONS'ta).

**Kabul ettiğim trade-off:** Fazladan bir tablo (`outbox`) ve bir relay süreci;
ayrıca at-least-once nedeniyle tüketicinin idempotent olması zorunlu. Karşılığında
DB↔NATS tutarlılığını çökme/erişilemezlik senaryolarında bile koruyorum.

---

## Karar 9 — F6 multi-pod çalışma: ShedLock (DB kilidi) + idempotent iptal (iki katmanlı savunma)

Süresi dolan rezervasyonları iptal edip **stoğu kampanya kovasına iade eden**
periyodik iş, 5 pod varken **aynı anda yalnızca bir pod'da** çalışmalı ve o pod
ölürse iş sahipsiz kalmamalı.

**Değerlendirdiğim naif yol:** Her pod'da `@Scheduled`. İş 5 kez paralel çalışır.
Reddedildi.

**Koordinasyon için değerlendirdiğim seçenekler:**

**Seçenek A — DB tabanlı kilit (ShedLock):** `@SchedulerLock` bir `shedlock`
tablosuna satır yazarak "bu iş şu ana kadar benim" der; yalnızca kilidi kapan pod
çalışır. `lock_until` süresi dolunca (kilidi tutan pod ölürse) başka pod devralır.

- (+) Ekstra altyapı yok; DB zaten var.
- (+) Kritik koordinasyon kilidini transactional store'da (DB) tutar — cache'in
  fault domain'inden ayrı.
- (+) `lock_until` mekanizması "pod ölürse devralınır" garantisini doğrudan verir.

**Seçenek B — Redis lock (Redisson / `SET NX PX`):** Redis zaten cache için var.

- (+) TTL-tabanlı lock doğal, ekstra tablo yok.
- (−) F6'nın doğruluğunu Redis'in fault domain'ine bağlar; Redis restart'ında
  lock state uçabilir, kısa çift-çalışma penceresi açılır. Redis'i cache rolünde
  tutma tercihine ters.

**Seçenek C — Kubernetes CronJob:** Kubernetes, her tetiklemede bu iş için ayrı
bir pod başlatır ve iş tamamlanınca pod'u sonlandırır. Uygun concurrency policy ile
uygulamanın beş pod'undan bağımsız, platform seviyesinde tek job çalıştırmak
mümkündür.

- (+) Periyodik iş, uygulama pod'larının scheduler koordinasyonundan ayrılır.
- (+) Dakikalık olmayan, daha seyrek ve uzun süren bakım/batch işleri için yaşam
  döngüsü ve kaynakları bağımsız yönetilebilir.
- (−) Her dakika çalışacak bu işte her tetikleme yeni bir JVM başlatır. Bu ortamda
  yaklaşık 30 saniyelik JVM/application warm-up maliyeti, bir dakikalık periyoda
  göre orantısızdır; iş daha başlamadan periyodun yaklaşık yarısı tüketilir.

**Seçtiğim: A (ShedLock, DB provider).** Redis sistemde cache için mevcut olsa da
koordinasyonun kritik doğruluk garantisini, veri tutarlılığının zaten yaşadığı
yere — DB'ye — koyuyorum. Böylece Redis (cache) çökse bile F6 koordinasyonu
etkilenmez; fault domain'ler ayrı kalır. Ayrıca çalışan uygulama JVM'lerini yeniden
kullandığım için dakikalık bir işte CronJob'un pod/JVM başlatma maliyetini ödemem.
CronJob'u daha seyrek veya daha uzun süreli işler için daha uygun bir seçenek
olarak bırakıyorum.

**İkinci savunma katmanı — idempotent zaman aşımı:** Leader election "tam olarak
tek pod" garantisini yalnızca best-effort verir (GC pause veya uzayan iş sırasında
lock süresinin bitmesi kısa bir çift-çalışma penceresi açabilir). Bu yüzden
koordinasyon **tek savunma hattım değil.** Native query yalnızca `ACTIVE` durumundaki
`BasketItem` satırlarını `EXPIRED` yapar ve stoğu yalnızca gerçekten geçiş yapan
satırların `quantity` toplamı kadar artırır. İki worker aynı rezervasyonu görse
bile ikincinin koşullu update'i 0 satır etkiler; stok iki kez iade edilmez. Yani:
**leader election çakışma olasılığını düşürür, koşullu/idempotent update çakışsa
bile doğruluğu korur.**

**Kabul ettiğim trade-off:** Bir `shedlock` tablosu ve best-effort tek-pod
garantisi. Doğruluğu koordinasyona değil idempotent update'e yaslayarak, en zayıf
koordinasyon senaryosunda bile veri bütünlüğünü koruyorum.

**BasketItem modeline taşınan uygulama şekli:** F6 her çalışmada süresi dolmuş
`ACTIVE` rezervasyonlardan sınırlı bir batch seçer. Repository'deki PostgreSQL
native query seçilen satırları koşullu olarak `EXPIRED` yapar, `UPDATE ...
RETURNING` sonucunu
`campaign_id` bazında gruplar ve `SUM(quantity)` kadar stoğu kampanya kovalarına
aynı transaction'da iade eder. Batch'in sınırlı olması, birikmiş rezervasyonların
tek ve uzun bir transaction ile çok sayıda satırı kilitlemesini önler. Doğruluk
ShedLock'a değil `ACTIVE → EXPIRED` koşuluna dayanır; yalnızca query'nin bu
geçişte başarılı olduğu satırların stoğu iade edilir.

**Sorgunun yeri — DB procedure yerine application repository:** İlk tasarımda bu
çok adımlı sorguyu PostgreSQL procedure'ü olarak saklayıp servis katmanından
tetiklemeyi düşündüm. Büyük şirketlerde karmaşık ve büyük sorguların DB'de
procedure olarak tutulup servis katmanından çağrılması yaygın bir yaklaşım olsa da
bu sistemde bunu zorunlu kılan paylaşılmış bir DB API'si, farklı istemciler veya
bağımsız bir DB release süreci yok. Projedeki diğer sorgular da uygulama içinde
tutuluyor. Bu nedenle tek biçimliliği ve kodla birlikte versiyonlanabilirliği
korumak için sorguyu `BasketItemRepository` içinde `nativeQuery = true` olarak
tutuyorum; runtime akışı bir stored procedure çağırmıyor.

**Migration evrimi (procedure → native):** İlk uygulamada bu çok adımlı iş gerçekten
bir procedure olarak yazılmıştı; `expire_idle_basket_items` V10'da kurulup V16'da
`CREATE OR REPLACE` ile güncellenmişti. Native query'ye geçtikten sonra procedure
hiçbir yerden çağrılmayan **ölü bir DB nesnesi** olarak kaldı. Bu kalıntıyı
**V20'de `DROP PROCEDURE` ile düşürüyorum**: kanon tek yol native query; `ddl-auto:
validate` altında ve ileride bakım açısından şemada çağrılmayan bir rutin bırakmıyorum.
Eşzamanlılık testi de (`ReservationExpirationPostgresTest.concurrentExpiryRestoresAReservationOnlyOnce`)
artık procedure'ü değil bu native query'yi iki worker'la yarıştırıyor; doğruluğun
`FOR UPDATE SKIP LOCKED` + `ACTIVE` guard'ına yaslandığını gösteren kanıt buradadır.

Scheduler bir çalışmada en fazla **10 × 500** satır işler. Her 500'lük batch
bağımsız transaction'dır; böylece iş birikimini tek seferde eritebilirken kilit
süresi ve transaction boyutu sınırlı kalır. Scheduler koordinatörü outer
transaction açmaz; aksi halde on batch çağrısı gerçekte tek uzun transaction'a
dönüşürdü. Bir batch 500'den az satır işlediğinde o çalışmadaki backlog'un
tükendiği kabul edilip döngü erken sonlandırılır.

Bu sınırlar uygulama konfigürasyonundadır: timeout `PT10M`, batch boyutu `500`,
çalışma başına en fazla batch `10`, schedule gecikmesi `PT1M`. Environment veya
application config ile değiştirilebilir ve değişiklik restart sonrasında etkin
olur. Batch boyutuna iş yüküne göre keyfi bir üst sınır koymuyorum; yalnızca
pozitif olmasını doğruluyorum.

Scheduler döngüsü ile native query'yi çalıştıran batch worker ayrı bean'lerdedir.
Her çağrı `REQUIRES_NEW` ile bağımsız fiziksel transaction açar. Bir batch exception ile
başarısız olursa o batch rollback olur, mevcut run hemen kesilir ve sonraki
scheduler tick'i kalan `ACTIVE` satırları yeniden dener; aynı run içinde hatadan
sonra yeni batch başlatılmaz. Deadlock oluşursa PostgreSQL transaction'lardan
birini deadlock kurbanı olarak iptal eder; bu hata da batch'i bütünüyle rollback
eder, scheduler altyapısı tarafından loglanır ve sonraki dakikadaki tetikleme veri
kaybetmeden kaldığı yerden devam eder.

Native query, scheduler döngüsünün erken sonlanabilmesi için sonuç olarak
**durumu değiştirilen BasketItem satır sayısını** döndürür. Bu değer stok adedi
değildir: döngü kontrolü satır sayısını, stok iadesi ise kampanya bazında
`SUM(quantity)` değerini kullanır.

Her batch adayları `created_at, id` sırasıyla (en eski rezervasyon önce)
`FOR UPDATE SKIP LOCKED` kullanarak seçer. `id` aynı oluşturulma zamanına sahip
satırlarda deterministik tie-breaker'dır. `SKIP LOCKED`, ShedLock'ın kısa süreli
çakışmasında ikinci worker'ın ilk worker'ın batch'ini beklemesi yerine başka
uygun satırlara ilerlemesini sağlar. Sonraki update yine `status = 'ACTIVE'`
koşulunu taşır; satır kilidi bu domain koşulunun yerine geçmez.

Batch boyutu query içinde sabitlenmez; `batchSize` parametresi olarak Java'dan
verilir. Varsayılan değer uygulama konfigürasyonunda 500'dür. Böylece
operasyonel ihtiyaçla 1000'e çıkarmak SQL/Flyway değişikliği gerektirmez.

**Zamanın tek kaynağı PostgreSQL'dir.** Query Java'dan cutoff timestamp'i
almaz; yalnızca timeout saniyesini alır ve eşiği
`CURRENT_TIMESTAMP - make_interval(...)` ile her bağımsız batch transaction'ının
başında hesaplar. `Basket`, `BasketItem`, `Order` ve `Report.createdAt` alanları da
ortak `BaseEntity` üzerinden DB tarafından üretilir. Böylece pod saat farkı hem
rezervasyon yaşını hem de ShedLock koordinasyonunu etkileyemez. Kullanıcı girdisi
olan `Campaign.startsAt/endsAt` bu standardın dışındadır. Geçmiş dağılımı üretmesi
gereken dış performans/demo SQL seed'i açık `created_at` yazabilen tek bilinçli
istisnadır; runtime `DataInitializer` DB saatini kullanır.

**Değerlendirdiğim alternatif:** Java'da `Instant.now()` ile cutoff ve entity
oluşturma zamanını hesaplayıp native query'ye timestamp geçirmek. Pod'ların saatleri
ve DB saatinin ayrışması tam sınırdaki rezervasyonların pod'a göre farklı sonuç
vermesine neden olacağı için eledim. DB-clock, hem veri hem kilit için tek zaman
otoritesi sağlar; karşılığında testlerin ve geçmiş tarihli seed'in açık SQL ile
zaman kurması gerekir.

---

## Karar 10 — F7 gün sonu raporu: virtual threads ile fan-out + per-item hata izolasyonu + timeout

500 ürün için, her biri 50-100ms'lik zenginleştirme adımı içeren rapor; sıralı
naif çözüm ~50sn sürüyor, hedef <10sn. Ayrıca bir zenginleştirme adımı patlarsa
raporun tamamı çökmemeli. İki ayrı problem var: **(1) paralelleştirme** ve
**(2) hata izolasyonu.**

Zenginleştirme adımı yapay gecikme, yani iş **I/O-bound (bekleme baskın)**, CPU
değil. Dolayısıyla çözüm çekirdek eklemek değil, beklemeleri üst üste bindirmek.

### (1) Paralelleştirme

**Seçenek A — `parallelStream()`:** En az kod.

- (−) Ortak `ForkJoinPool.commonPool`'u kullanır; havuz boyutu çekirdek sayısına
  bağlıdır (I/O-bound iş için yanlış boyut) ve havuz tüm uygulamayla paylaşılır.
  Havuz boyutu kontrol edilemez. Bu iş için zayıf.

**Seçenek B — İzole `ExecutorService` + `CompletableFuture`:** Kendi thread
havuzunu tanımlar, boyutunu I/O profiline göre ayarlarsın (bekleme baskın olduğu
için çekirdekten çok daha yüksek, ör. 32-64). 500 `supplyAsync(...)` bu havuzda,
`allOf().join()` ile toplanır.

- (+) Havuz izole ve boyut kontrollü; klasik ve Java 17 uyumlu.
- (−) Havuz boyutunu elle ayarlamak ve gerekçelendirmek gerekir; boyut sabit bir
  sihirli sayı olmamalı, bekleme/servis oranına dayanmalı.

  > **Not — B ile nasıl yapardım:** `ThreadPoolExecutor` ile örn. 32-64
  > thread'lik izole bir havuz kurar, boyutu şu bütçeye göre seçerdim:
  > 500 iş × ~75ms / 10sn hedef → en az ~4× paralellik yeterli, pay bırakıp
  > 32-64 seçilir. Bu havuzu uygulamanın geri kalanından ayrı tutar, connection
  > pool boyutuyla hizalar ve `@Bean` olarak yönetirdim. Virtual threads yerine
  > Java 17'de kalınsaydı seçeceğim yol bu olurdu.

**Seçenek C — Java 21 virtual threads:** Her ürün bir virtual thread
(`Executors.newVirtualThreadPerTaskExecutor()`). Havuz boyutu derdi yok; virtual
thread'ler I/O beklerken carrier thread'i bloke etmez.

- (+) I/O-bound fan-out'un doğal aracı; "havuz kaç thread olmalı" sorusunu
  tamamen ortadan kaldırır. 500 eşzamanlı bekleme ucuzdur.
- (−) Java 21 gerektirir (ödev tabanı Java 17+); bilinçli bir bağımlılık kararı.

**Seçtiğim: C (virtual threads, minimum Java 21 / Java 21+).** İş baskın olarak beklediği için
virtual threads en doğru araç: her ürünü kendi virtual thread'inde çalıştırıp
beklemeleri üst üste bindiriyorum, ve B'nin en kırılgan yeri olan "havuz boyutu
neden bu?" sorusunu tümden eledim. Java 17'de kalsaydım B'yi (yukarıdaki notta
anlattığım izole, boyutu gerekçeli havuz) seçerdim.

**Kritik nokta — sınır kaybolmaz, alt kaynağa taşınır:** Virtual thread sayısı
sınırsız açılabilir ama zenginleştirme adımı DB/harici kaynağa gidiyorsa gerçek
paralellik sınırı **connection pool** olur (500 VT aynı anda DB'ye giderse
HikariCP default 10 darboğaz yapar, VT'ler bağlantı için bekler). Bu yüzden gerçek
eşzamanlılığı connection pool boyutu (ya da bir `Semaphore`) ile bilinçli
sınırlıyorum; VT boyutu değil, alt kaynak kapasitesi paralelliğin gerçek tavanı.

### (2) Hata izolasyonu

Her ürünün işi kendi hatasını yutmalı; biri patlayınca `allOf`/toplama adımı tüm
raporu düşürmemeli.

- Her göreve `.exceptionally(ex -> ProductResult.failed(productId, ex))` eklenir:
  patlayan adım exception fırlatmak yerine "bu ürün başarısız" taşıyan bir sonuç
  nesnesine dönüşür.
- Rapor iki bölümlü döner: **başarılı ürünler + başarısız olanların listesi
  (id + sebep).** Admin "480 hesaplandı, 20 şu sebeple başarısız" görür.
- **Reddettiğim alternatif:** Global try-catch. Tek hata ya tüm raporu düşürür ya
  da hangi ürünün patladığını gizler; ödevin "tamamı çökmemeli" kısıtının doğru
  okuması sessizce eksik rapor değil, kısmi sonucu **görünür** kılmaktır (graceful
  degradation).

**Ek — per-item timeout:** Her zenginleştirme çağrısına
`orTimeout`/`completeOnTimeout` ile bir timeout konur. Yavaş bir adım tüm raporun
10sn bütçesini yemesin; süresi geçen ürün de "başarısız/timeout" olarak kısmi
sonuca düşer. Böylece hata izolasyonu ile performans bütçesi aynı mekanizmada
birleşir.

**Kabul ettiğim trade-off:** Java 21'e bağımlılık (17 yerine) ve gerçek
paralelliği connection pool ile sınırlama zorunluluğu. Karşılığında havuz-boyutu
ayarını elden çıkarıyor, I/O-bound fan-out'u en doğal araçla çözüyorum.

> **Java sürümü — proje geneli kararı:** Virtual threads yalnızca F7 için değil,
> tüm proje için minimum Java 21'i (Java 21+) taban alıyorum. Tek bir uygulama olduğu için karışık
> sürüm anlamsız; `pom.xml` (`<java.version>21</java.version>`) ve Docker base
> image (`eclipse-temurin:21-jre`) tutarlı biçimde 21'e sabitlenir. Ödev "Java
> 17+" dediği için bu bilinçli bir üst sürüm tercihidir; F7 dışında F5 relay'i ve
> NATS I/O gibi diğer I/O-bound noktalar da aynı VT modelinden faydalanabilir.

> **Not:** Bu karar F7'nin _hesaplama_ tarafını (paralel fan-out + hata
> izolasyonu) kapsar. F7'nin _yürütme modeli_ (senkron endpoint yerine asenkron,
> dayanıklı rapor job'ı) "Benim eklemem" başlığı altında Karar 11'de ele alınır.

---

## Benim Eklemem (Karar 11) — F7'yi dayanıklı, asenkron rapor job'ına dönüştürmek

**Gereksinimlerde yazmayan ama üretimde başa gelecek problem:** F7'nin senkron
endpoint hali, 10 saniyelik bir hesabı tek bir HTTP isteği içinde tutar. Bu
üretimde kırılgandır: istek timeout'a girer, client bağlantısı koparsa iş boşa
gider, retry işi baştan yapar, ve hesap sırasında pod ölürse geriye hiçbir şey
kalmaz. Raporu bir **kaynak** ve üretimini **dayanıklı bir job** olarak
modelleyerek bunu çözüyorum. Bu bölüm üç alt problemi kapsıyor: (a) asenkron job
yaşam döngüsü, (b) node ölünce kaldığı yerden devralma, (c) tetikleme kuralı
(günde 1 + açık, versiyonlu regenerate).

### (a) Asenkron job yaşam döngüsü

`POST /api/admin/reports` senkron hesap yapmaz; bir `report` kaydı (PENDING) oluşturup
**202 Accepted + reportId** döner. Hesap arka planda, Karar 10'daki virtual-thread
fan-out'la yürür. `report`: `status` (PENDING → RUNNING → COMPLETED / FAILED),
`processed_count`, `total_count`. `GET /api/admin/reports/{id}` son durumu döner —
kullanıcı PENDING/RUNNING ise "500'den 340 işlendi" görür, COMPLETED ise kısmi
sonuç dahil (Karar 10: 480 ok / 20 fail) tam raporu. PENDING/RUNNING sırasında
ürün kalemleri dönmez; yalnız metadata ve ilerleme görünür. İlerleme, ürün
işlendikçe DB'deki sayacı güncelleyerek tutulur; frontend bunu poll eder.

Rapor günü uygulama saatinden değil, `Europe/Istanbul` session saat dilimindeki
PostgreSQL `CURRENT_DATE` değerinden gelir. Her sürüm oluşturulurken
`data_cutoff_at = CURRENT_TIMESTAMP` dondurulur; aggregation yalnız
`[report_date 00:00, data_cutoff_at)` aralığındaki PAID siparişleri okur. Böylece
resume aynı veri penceresini tekrar kurar, açık regenerate ise daha yeni cutoff ile
o günün güncel verisini içeren yeni sürüm üretir.

### (b) Node ölünce kaldığı yerden devralma — **seçtiğim: resumable**

Bu, F6'daki "tek pod çalışsın"dan farklı bir problem: iş **zaten başlamış**, onu
yürüten pod ölmüş, ve yarıda kalan durumu var. ShedLock tek başına çözmez —
çöken pod'un bıraktığı RUNNING job asılı kalır.

**Değerlendirdiğim iki seçenek:**

- **Baştan başla:** Devralan pod işi sıfırdan yapar. Basit, ürün-seviyesi
  kalıcılık gerektirmez; ama 10sn'lik işi tekrarlar ve ilerleme boşa gider.
- **Kaldığı yerden devam (resumable):** Her ürün sonucu tamamlandıkça kalıcı
  yazılır; devralan pod işlenmiş ürünleri atlayıp kalanları işler.

**Seçtiğim: resumable.** Mekanizma:

- Her ürün sonucu bir `report_item` satırı olarak, hesaplandıkça yazılır.
- **`(report_id, product_id)` üzerinde unique constraint + upsert:** devralma
  anında bir ürün yarıda kalmış olabilir (sonuç yazılmadan ya da commit olmadan
  pod öldü). Idempotent yazım sayesinde devralan pod aynı ürünü tekrar işlese
  bile çift satır oluşmaz. (Bu, F1 stok düşümü ve tetikleme idempotency'siyle
  aynı felsefe: doğruluğu uygulama kontrolüne değil, DB constraint'ine yaslamak.)
- **Stale job tespiti:** `report` satırında `heartbeat_at`; yürüten pod periyodik
  günceller. Bir job RUNNING ama heartbeat'i eşik süredir güncellenmemişse sahibi
  ölmüş demektir. ShedLock ile korunan bir "reaper" (F6'nın kardeşi) bu stale
  job'ları PENDING'e çekip yeniden yürütülmeye açar. Devralan pod `report_item`'a
  bakıp kalan ürünleri işler.
- Claim sırasında üretilen benzersiz `run_token` fencing anahtarıdır. Reaper eski
  owner'ı düşürdüğünde token değişir; geç kalan worker yeni owner adına kalem,
  heartbeat veya terminal durum yazamaz.

**Kabul ettiğim trade-off:** Ürün-seviyesi kalıcılık (her ürün için bir yazım) ve
idempotent upsert maliyeti. Karşılığında bir pod ölse bile rapor sıfırdan
başlamaz ve iş sahipsiz kalmaz.

### (c) Tetikleme: günde 1 + açık, versiyonlu regenerate — **seçtiğim: versiyonlu**

Normal `POST /api/admin/reports`, o gün aktif job varsa onu 202 ile; geçerli
COMPLETED rapor varsa onu 200 ile döndürür. Yeni sürüm kendiliğinden başlamaz.
Admin yalnız `POST /api/admin/reports/{id}/regenerate` ile, bugünün geçerli
COMPLETED raporunu açıkça yeniden üretir.

- **"Günde 1" yapısal olarak, race'e kapalı:** Naif "önce SELECT var mı, yoksa
  INSERT" multi-pod'da iki eşzamanlı tetiklemeye açıktır. Bunun yerine **partial
  unique index** — `report_date` için `status IN (PENDING, RUNNING)` olan satırlar
  benzersizdir. İkinci eşzamanlı tetikleme constraint ihlaliyle düşer; "bugün için
  zaten bir rapor üretiliyor" olarak yorumlanır. (Yine F1 felsefesi.)
- **Regenerate = versiyonlama (silme değil):**
    - Değerlendirdiğim alternatif eskiyi **silip yeniden yaratmak**tı — basit ama
      denetim izi kaybolur. **Versiyonlamayı seçtim:** aynı `report_date` için artan
      `version`; unique index `(report_date, version)`.
    - Regenerate, yeni bir `version`'lı PENDING job başlatır. O COMPLETED olana
      kadar kullanıcı hâlâ önceki COMPLETED versiyonu görür (boş ekran yok); yeni
      versiyon tamamlanınca "geçerli rapor" ona kayar (en yüksek `version`'lı
      COMPLETED). Eski versiyonun `superseded` alanı true yapılır, silinmez.

**Kabul ettiğim trade-off:** Versiyonlama, "günün geçerli raporu hangisi"
sorgusunu (en yüksek version'lı COMPLETED) ve supersede geçişini yönetmeyi
gerektirir; sil-yeniden-yarat daha basit olurdu. Karşılığında denetim izi kalır ve
regenerate sırasında kullanıcı hiçbir an rapor görmeden kalmaz.

### Neden bu, "herkesin aklına gelen ilk şey" değil

Buradaki değer canlı bir progress bar değil (o bir UX detayı); **job'ın dağıtık
dayanıklılığı**: pod ölünce kaldığı yerden devralma, idempotent tekil yazımla
yarıda kalan ürünü tolere etme, ve tetiklemeyi DB constraint'iyle race'e kapatma.
Bunlar sistemin geri kalanındaki tutarlılık felsefesinin (F1, F5, F6) rapor
üretimine taşınmış hali.

### Bilinçli kapsam dışı (LIMITATIONS'a taşınan)

**Canlı push (SSE/WebSocket).** İlerlemeyi frontend'e anlık itmek için SSE ya da
WebSocket kurulabilirdi. Multi-node'da bunun doğru biçimi, event'i tüm node'lara
yayan merkezî bir pub/sub gerektirir — job pod A'da çalışırken kullanıcının
bağlantısı pod B'ye düşebilir. **Daha önce bir projemde WebSocket + Redis pub/sub
ile mesajları multi-node olarak ilgili node'a ilettim**, dolayısıyla bu kalıbı
biliyorum. Bu ödevde ilerleme için **polling yeterli** (job DB'de `status` +
`processed_count`/`total_count` tutuyor, `GET` ile okunuyor) ve pod-agnostiktir;
canlı push'u bilinçli olarak kapsam dışı bıraktım.

---

## Karar 12 — Müşteri segmentasyonu: senkron metrikler + gece batch segmentler + FIRST_TIME istisnası

F2 fiyatlandırması müşteri segmentine bakar (Karar 5). Segmentler tek-değerli
değil çok-değerli: bir müşteri aynı anda birden çok segmente ait olabilir (ör.
`PREMIUM_CUSTOMER` + `PRICE_SENSITIVE` + `CORPORATE_CUSTOMER`). Segmentleri iki
kaynağa ve üç güncelleme temposuna ayırıyorum.

### Segment kaynakları

**Atanmış segmentler** — `PREMIUM_CUSTOMER`, `CORPORATE_CUSTOMER`. Sipariş
geçmişinden türemez; üyelik/hesap tipi gibi kalıcı, elle yönetilen nitelikler.
`user_assigned_segment` join tablosunda tutulur (user_id, segment,
opsiyonel `assigned_at`/`expires_at`). Join tablosunu tercih etme sebebim:
atanma zamanı/bitişi gibi meta veriyi taşıyabilmesi ve "tüm kurumsal müşteriler"
gibi sorguları index'li yapabilmesi — tek array kolonu bunları vermez.

**Türetilmiş segmentler** — `FIRST_TIME_BUYER`, `ACTIVE_CUSTOMER`,
`HIGH_VALUE_CUSTOMER`, `DORMANT_CUSTOMER`, `CHURN_RISK`, `PRICE_SENSITIVE`.
Müşterinin davranış metriklerinden hesaplanır. (`LOYAL_CUSTOMER` bilinçli olarak
kapsam dışı bırakıldı: "son 3 ayın her birinde ≥2 sipariş" tanımı özet
metriklerle türetilemeyip ayrı bir aylık-dağılım sorgusu gerektiriyordu; sadeleştirme
için çıkarıldı.)

### Metrikler — sipariş transaction'ı içinde senkron/inline

Ham metrikler ayrı bir `user_metrics` kaydında materialize edilir ve sipariş
sonlandığında (PAID / CANCELLED / FAILED) **aynı transaction içinde artımlı**
güncellenir — ayrı bir async event akışı (NATS vb.) yoktur. Deterministik
artımlar: `completedOrderCount`, `totalSpent`, `averageOrderValue`,
`lastCompletedOrderDate`, `discountedOrderCount`/`discountedOrderRate`,
`cancelledOrderCount`, `returnedOrderCount`. Böylece fiyatlandırma anında bu
metrikler tazedir.

**Kabul ettiğim trade-off:** Metrik güncellemesi sipariş yazma yolunun (F1 hot
path) parçası olur — her başarılı siparişte müşterinin metrik satırına bir UPDATE
daha. Bu, müşteri başına bir serileşme noktası yaratır (kampanya başına değil, çok
daha az sıcak). Karşılığında metrik, sipariş commit'ine bağlıdır: sipariş rollback
olursa metrik de geri döner — iptal olan siparişin sayılmaması istenen davranıştır.

### Zaman-pencereli metrikler + segment materializasyonu — gece batch (ShedLock)

Bazı metrikler **zaman geçtikçe** değişir, sipariş olmasa bile
(`completedOrderCount30d/90d/365d`, `totalSpent90d`, `daysSinceLastCompletedOrder`,
`preferredCategoryId`, `preferredSellerId`). Bunları hiçbir sipariş event'i
tetikleyemez; her gece batch yeniden hesaplar. Aynı batch, güncel metriklere göre
türetilmiş segmentleri hesaplayıp `user_segment` tablosuna materialize eder.

Bu gece işi 5 pod'da **aynı anda tek pod'da** çalışmalı — F6 ile birebir aynı
problem. Aynı ShedLock (DB kilidi) mekanizmasını burada da kullanıyorum;
koordinasyon aracını tekrar icat etmiyorum (bkz. Karar 9).

### FIRST_TIME_BUYER istisnası — tek senkron-yönetilen türetilmiş segment

Diğer türetilmiş segmentler gece batch'te materialize edilir; `FIRST_TIME_BUYER`
edilemez. Müşteri ilk siparişini verdiği an artık FIRST_TIME değildir ve (belki
aynı gün) ikinci siparişinde ilk-alışveriş indirimini **tekrar almamalıdır**.
Bunu gece batch'e bırakmak yanlış indirim penceresi açar. Bu yüzden
`FIRST_TIME_BUYER`, ilk sipariş PAID olunca metrik güncellemesiyle **aynı
transaction'da** silinir. Tek istisna budur; diğerleri batch'te.

### Kabul edilen tutarlılık trade-off'u (segment gecikmesi)

Metrikler senkron (taze), türetilmiş segmentler gece batch'te materialize
(≤1 gün gecikmeli). Yani müşteri bugün `HIGH_VALUE` eşiğini geçse bile o segmenti
ertesi güne kadar almaz; bugünkü fiyatlandırma eski segment kümesiyle çalışır. Bu
gecikmeyi bilinçli kabul ediyorum: HIGH_VALUE, DORMANT, CHURN_RISK, PRICE_SENSITIVE
gibi segmentler bir günlük gecikmeye toleranslıdır. **Yanlış-indirim riski taşıyan
tek segment olan FIRST_TIME_BUYER senkron ele alındığı için** bu gecikme finansal
bir soruna yol açmaz.

Ayrıca kurala giren sinyallerin tazeliği tek tip değil: iptal/iade sayaçları ve
`FIRST_TIME_BUYER` senkron (taze); `preferredCategoryId`/`preferredSellerId` ve
pencere-metrikleri gece batch (≤1 gün gecikmeli). Bir kural bu sinyalleri okurken
tazeliğin bu farkı geçerlidir.

**Üretimde:** Gecikmeye toleransı düşük başka segmentler çıkarsa, ya onları da
FIRST_TIME gibi senkron ele alır ya da batch sıklığını artırırdım (ör. saatlik) —
ama tam-senkron segment materializasyonu her siparişe segment yeniden-hesabı
ekleyeceği için hot path maliyeti nedeniyle bilinçli tercih edilmedi.

---

## Karar 13 — Kampanya fiyatı mutlak değil, türetilir; `CampaignType` bir indirim mekaniğidir

**Seçtiğim:** Kampanya mutlak bir satış fiyatı (`specialPrice`) tutmaz; bir indirim
mekaniği taşır — `CampaignType` ∈ {`PERCENTAGE_DISCOUNT`, `FIXED_DISCOUNT`,
`FIXED_PRICE`} + tek bir `discountValue`. Efektif kampanya fiyatı, ürünün
`basePrice`'ından bu mekanikle **anlık** hesaplanır (yüzde: `base·(1 − v/100)`,
sabit indirim: `base − v`, sabit fiyat: `v`).

**Değerlendirdiğim alternatif:** Kampanyada mutlak `specialPrice` saklamak (ilk
model); fiyat `basePrice`'tan bağımsız tek bir sayı olurdu.

**Neden elediğim:** (1) Senaryonun kendi örneği indirimi *göreli* tanımlıyor:
"500 adet kulaklık **%60 indirimle**" — saklanmak istenen niyet bir yüzdedir, mutlak
bir fiyat değil. (2) Mutlak fiyat, `basePrice` değişince kampanyayı elle güncellemeyi
gerektiren ikinci bir örtük senkron noktası yaratır; türetme tek doğruluk kaynağını
(`basePrice`) korur. (3) "Donmuş fiyat" ihtiyacı da kaybolmuyor — `FIXED_PRICE` tipi
tam olarak bunu, `basePrice`'tan bağımsız mutlak fiyatı ifade eder. Yani yeni model
eski `specialPrice`'ın karşıladığı her durumu karşılıyor, üstüne yüzde/sabit indirimi
de ekliyor (daha ifadeli).

**Kabul ettiğim trade-off:** (1) Fiyat her okunduğunda küçük bir hesap + açık bir
yuvarlama kuralı (`RoundingMode`, scale) gerektirir; bunu F2 fiyat hattında
sabitleyeceğim. (2) Fiyat türetildiği için geçmiş, canlı veriden yeniden üretilemez;
`OrderItem` snapshot'ı girdileri de dondurmak zorunda kaldı (Karar 4 buna göre
genişledi). (3) `basePrice` aktif bir kampanya sırasında düzenlenirse yüzde/sabit-
indirimli kampanyaların fiyatı sessizce kayar; bunu `basePrice` düzenlemesini aktif
kampanya varken kısıtlayarak ya da `FIXED_PRICE` kullanarak yönetirim (operasyonel
kural, LIMITATIONS adayı).

> **Açık madde — F2 ile kesişim:** `CampaignType` daha önce F2'nin bir fiyat-kuralı
> girdisiydi (flash/standart ekseni; Karar 5, 5b'deki "kampanya tipi indirimi"
> örneği). Artık `CampaignType` bir indirim mekaniği ve flash/standart ekseni
> modelden çıktı. F2'nin "kampanya tipine göre değişen kural" gereksinimini bu yeni
> tiple mi (yüzde/sabit üzerinden) karşılayacağız, yoksa F2 yalnızca segment + sepet
> eksenlerinde mi kalacak — bu, F2 inşa edilirken netleşecek ve Karar 5b'deki örnek
> ona göre güncellenecek.

---

## Karar 14 — Sepet ve sipariş ayrı: rezervasyon ve fiyat teklifi sepette, muhasebe snapshot'ı siparişte

**Seçtiğim:** İki ayrı yaşam döngüsünü iki ayrı varlık çiftine ayırıyorum:

- **`Basket` / `BasketItem`** — kullanıcının stoğu _rezerve ettiği_ ama henüz
  ödemediği kalemler. Sepete ekleme (`reserve`) kampanya kovasından atomik stok
  düşer (F1/Karar 6 bu yola taşınır). `BasketItem` tek başına fiyat snapshot'ı
  taşımaz; fiyat teklifi bütün aktif sepet ve sabitlenmiş kural sürümü için üretilir
  (Karar 5d–5f).
- **`Order` / `OrderItem`** — yalnızca **ödeme anında** oluşan kayıt. Ödemede
  sepetteki aktif kalemler tek bir `Order`'a, her `BasketItem` bir `OrderItem`'a
  dönüşür ve fiyat snapshot'ı (Karar 4/13) **tam bu anda** alınır.

**Neden kalem snapshot'ı değil, sepet fiyat teklifi:** F2 kuralları kullanıcı
segmentine ve bütün sepet içeriğine bakabildiği için bir kalemin nihai fiyatı tek
başına belirlenemez. Sepet değiştiğinde bütün fiyat teklifi geçersizleşir ve yeniden
hesaplanır; sepet değişmezse kullanıcıya gösterilen teklif rezervasyon süresince
korunur (Karar 5e). `OrderItem` snapshot'ı ise ödeme tamamlandığında muhasebe
geçmişini değişmez kılar. Böylece kısa ömürlü ve yeniden üretilebilen sepet teklifi
ile kalıcı satış kaydı birbirine karıştırılmaz.

**Değerlendirdiğim alternatif:** Tek `Order` varlığı; `RESERVED` durumu sepeti,
`PAID` ödenmişi temsil eder (önceki model — `Order.java`'daki "basket gibi davranıyor"
TODO'su bunu işaret ediyordu).

- (−) Tek tabloda iki zıt anlam: RESERVED kayıt kısa ömürlü, sepet değişince
  geçersizleşen bir fiyat teklifi taşırken PAID kayıt değişmez muhasebe snapshot'ı
  taşırdı — aynı satırın iki farklı şekli olurdu.
- (−) En çok yazılan RESERVED satırları ile değişmez PAID geçmişi aynı tabloda
  karışır; F1 rezervasyonu/F6 iptali ile F3/F7 okuma yolları çakışır.

**Ayırmanın kazandırdığı:** `Order`/`OrderItem` değişmez, yalnızca-eklenen bir ödeme
geçmişi olur (F3/F7 buradan okur); `Basket`/`BasketItem` ise sıcak, kısa ömürlü
rezervasyon durumu. Karar 1'in "en çok yazılan satırı en çok okunandan izole et"
ilkesinin bir üst katmana taşınmış hali.

**14a — Stok düşümü sepete eklemede olur (F1 buraya taşınır).** `reserve` = kampanya
kovasını _rezerve etmek_; atomik koşullu update (`UPDATE stock SET
remaining = remaining - :q WHERE campaign_id = :c AND remaining >= :q`, Karar 6) tam
bu noktada çalışır. Ödemede stoğa tekrar dokunulmaz (zaten düşüldü). Böylece
flash-sale'de yarışılan an sepete eklemedir, ödeme değil.

**14b — Rezervasyon süresi (F6) kalem bazında.** Stok kalem bazında düşüldüğü için
10 dk'lık pencere de kalem bazında: her `BasketItem`'ın `createdAt`'i ve `status`'ü
(`ACTIVE → EXPIRED | CONVERTED`) vardır. F6 reaper'ı süresi dolan **ACTIVE** kalemi
koşullu update ile `EXPIRED`'a çeker ve o kalemin adedini kovaya iade eder (Karar 9'un
idempotent iptali; hedef artık `order` değil `basket_item`).

- **Değerlendirdiğim alternatif:** süreyi sepet (Basket) bazında tutmak.
- **Neden elediğim:** kullanıcı sepete kalem eklemeye devam ederek saati sıfırlar ve
  stoğu süresiz tutabilirdi; ya da yeni eklenen kalem eski kalemle birlikte haksızca
  zaman aşımına uğrardı. Kalem bazında pencere her rezervasyonu kendi zamanından
  yaşlandırır.

`BasketItem.createdAt`, runtime'da pod saatinden yazılmaz; `Basket`, `Order` ve
`Report` ile aynı DB-clock tabanlı `BaseEntity` sözleşmesini kullanır. Bu ortak
alanın setter'ı yoktur ve update'e kapalıdır. Kampanya penceresindeki `startsAt`
ve `endsAt` ise iş kullanıcısının belirlediği zamanlar olduğu için entity oluşturma
zamanı standardına dahil değildir.

**14c — Kullanıcı başına tek `Basket` (kalıcı konteyner).** `user_id` üzerinde
unique; `reserve` müşterinin sepetini bulur ya da oluşturur, aktif kalemi ekler.
Ödemede aktif kalemler `Order`'a taşınır ve `CONVERTED` işaretlenir; sepet satırı
silinmez, yeniden kullanılır. Konteynere ayrı bir durum kolonu koymuyorum; yaşam
döngüsü kalem düzeyindedir.

**Kabul ettiğim trade-off:** Fazladan iki tablo (`basket`, `basket_item`) ve ödeme
anında sepet→sipariş dönüştüren bir adım. Karşılığında sepet (kısa ömürlü fiyat
teklifi, sıcak rezervasyon) ile sipariş (donmuş fiyat, değişmez geçmiş) fiziksel ve
semantik olarak ayrılır; her biri kendi sorgu profiline temiz oturur.

**Bu kararla güncellenen önceki kararlar:**

- **Karar 4:** muhasebe snapshot'ı "satış anında" = **ödeme anında** `OrderItem`'a
  alınır; `BasketItem` fiyat snapshot'ı taşımaz, sepet ise ayrı bir fiyat teklifi
  kimliği taşır.
- **Karar 6:** koşullu atomik stok düşümü `reserve` (sepete ekleme) yolunda çalışır.
- **Karar 9 (F6):** süresi dolan rezervasyonun iptali ve stok iadesi artık `order`
  üzerinde değil `basket_item` üzerinde; koşullu/idempotent update aynen geçerli.
  `Order.status = RESERVED` artık kullanılmaz — `Order` yalnızca ödemede `PAID`
  olarak doğar.

---

## Karar 15 — Demo arayüzü + basit form-login security (bilinçli olarak orijinal kapsam dışı)

**Branch kapsamı (2026-07-20):** Bu kararın UI/Form-login uygulaması yalnızca
`full-stack` branch'inde bulunur. Mülakat için kanonik `main` branch'i, aşağıdaki
demo sunum katmanını içermez; ödevde istenen backend endpoint'leri, scheduler/worker
sınıfları ve testler iki branch'te de korunur.

**Bağlam:** Ödev backend odaklı; auth ve UI bilinçli olarak kapsam dışıydı
(LIMITATIONS §7, ROADMAP "yapılmayacaklar"). Gezinme/demo amacıyla — çekirdek
doğruluk işine dokunmadan — server-rendered bir arayüz ve basit bir kimlik
doğrulama eklendi. Bu katman **demo**dur; graded F1/F7 iş mantığı ayrı kalır.

**Ne yaptım:**

- **Spring Security form-login** (`SecurityConfig`): `/login` özel sayfa,
  `/admin/**` → `hasRole('ADMIN')`, kalan her şey `authenticated`, CSRF açık
  (tüm form post'ları Thymeleaf token'ı taşır). Parola `BCryptPasswordEncoder`.
- **DB-backed kullanıcılar** (`app_user`, V5 + V9): profil (`name`, `email`), kimlik
  doğrulama ve domain sahipliği tek kayıttadır. Tek `role` sütunu kullanılır (ayrı
  authorities tablosu değil). Principal doğrudan `AppUser.id` taşır. Seed satırları
  runtime'da `encode("1234")` ile üretilir — migration'a açıklanamayan bir hash
  gömülmez. İki kullanıcı: `user`/ROLE_USER, `admin`/ROLE_ADMIN.
- **8 Thymeleaf ekranı:** login, `/ui/campaigns`, `/ui/basket`, `/admin/orders`,
  `/admin/reports` (liste + oluştur), `/admin/reports/{id}` ve
  `/admin/campaigns/new`, `/admin/campaigns/{id}/edit`. UI ayrı `web`
  paketinde ve `/ui`, `/admin` prefix'lerinde; graded REST yüzeyiyle (`/campaigns`,
  `/baskets`, `/orders`) mapping çakışması olmasın diye.
- **Kampanya oluşturma ekranı:** yalnızca ADMIN erişir ve mevcut
  `CreateCampaignRequest` alanlarını toplar. DTO stok adedi taşımadığı için servis,
  her kampanyada bulunması gereken `Stock` satırını `remaining = 0` ile aynı
  transaction'da oluşturur. Böylece kampanya vitrinde görünür ama ayrıca stok
  atanmadıkça satışa açıkmış gibi davranmaz.
- **Sepet ekranı display-only:** reserve/pay yazma yolu (F1/Karar 6, 14) UI'dan
  tetiklenmez; butonlar pasif. Ekranlar salt-okunur repository sorgularıyla beslenir.
- **Rapor UI'ı:** İlk demo adımında `report` (V6) yalnızca başlık tablosuydu.
  2026-07-19'da V13 ve Karar 10/11 uygulamasıyla gerçek asenkron F7 akışına,
  polling ilerlemesine ve ürün kalemlerine yükseltildi.

**Elenen alternatifler:**

| Yapmadım | Çünkü |
| --- | --- |
| In-memory kullanıcı (`InMemoryUserDetailsManager`) | Sepet/sipariş sahipliği kalıcı kullanıcı kimliği gerektirir; DB-backed daha tutarlı. |
| SQL'e gömülü bcrypt hash | Savunmada açıklanamayan opak string; runtime encode daha savunulabilir. |
| Gerçek reserve/pay (F1) UI'dan | F1 graded çalışma; demo altında yarım implemente edip savunma yükü yaratmak yanlış. |
| Senkron gerçek F7 raporu | Karar 10/11 async/resumable tasarımıyla çelişirdi; placeholder ile o karar korunur. |
| Kampanya formuna DTO dışı stok alanı eklemek | İstenen yüzey `CreateCampaignRequest`; stok atama ayrı bir komut olarak kalmalı. Formun sessiz bir varsayılan stok üretmesi yerine güvenli değer olan `0` seçildi. |

**Karar 11 ile ilişki:** V6'daki bilinçli placeholder, V13 ile veri kaybetmeden
terminal legacy kayda çevrildi; `Report` + `ReportItem`, partial unique index,
run-token fencing ve resumable yazım artık hedef değil çalışan uygulamadır.

### 15a — Thymeleaf veri render etmez; ekranlar aynı-origin REST çağrısı yapar

**Değişiklik (2026-07-18):** Demo ekranlarının veri akışı client-side REST olarak
değiştirildi. Thymeleaf artık yalnızca ortak navigasyonu ve boş HTML kabuğunu
üretir. Kampanya, sepet, admin sipariş ve rapor ekranları veriyi JavaScript
`fetch` çağrılarıyla alır; kampanya oluşturma ve rezervasyon komutları da JSON
REST isteğidir. Login/logout, Spring Security'nin form-login akışı olarak kalır.

**Gerekçe:** Ayrı bir React/Vite uygulaması aynı ekranları ve tasarımı ikinci bir
frontend toolchain'ine taşıyacaktı. Karar 16 sonrasında browser için same-origin
yüzeyi `nabiz-ui` REST proxy'si sağlar; form-login oturumu UI'da kalır, CORS
açılmaz. CSRF kapatılmadı: yazma istekleri, ortak navigasyondaki Thymeleaf formunun
ürettiği token'ı `X-CSRF-TOKEN` başlığında UI'ya gönderir.

**Sınır:** `BasketService.pay` ve gerçek F7 üretimi henüz tamamlanmadığından UI bu
işlemleri varmış gibi göstermez. REST'e geçiş, eksik domain davranışını sahte bir
frontend davranışıyla doldurmaz. 15'teki "display-only" rezervasyon tercihi bu
alt kararla kaldırılmış, mevcut tamamlanmış `reserve` akışı UI'a açılmıştır.
Kampanya düzenleme ekranı hedef kaydı `GET /campaigns/{id}` ile yükler ve değişikliği
`PUT /campaigns/{id}` ile gönderir; kampanyanın bağlı olduğu ürün bu ekranda salt
okunur kalır.

`GET /basket` ve `POST /basket/reserve` opsiyonel `userId` kabul eder.
Bu değer yalnızca `ROLE_ADMIN` için hedef birleşik kullanıcı kimliği olarak dikkate
alınır. Admin parametre göndermezse, `ROLE_USER` ise parametreyi gönderse de
principal içindeki kendi `AppUser.id` değeri kullanılır. Böylece hedef kullanıcı
seçme yetkisi istemcinin parametre göndermesine değil doğrulanmış role dayanır.

### 15b — Fiyat kuralı yönetim ekranı da REST-backed bir HTML kabuğudur

Admin fiyatlandırma ekranı `/admin/pricing-rules` altında tek bir çalışma alanıdır.
Thymeleaf yalnızca ortak navigasyon, erişilebilir HTML kabuğu ve mevcut CSRF token'ını
üretir; aktif/taslak kural seti, condition/effect kataloğu, referans seçenekleri ve
publish komutları `/api/admin/pricing/**` REST uçlarından `apiFetch` ile alınır.

Ekran aktif sürüm özetini, aktiften taslak oluşturmayı, kural tanımı ekleme/düzenleme/
silme işlemlerini, iki faz içindeki sıralamayı, server validation hatalarını ve
publish onayını gösterir. Segment, kategori, kampanya ve ürün seçenekleri template'e
gömülmez; REST kataloğundan yüklenir. Tarayıcı state'i yalnızca düzenleme kolaylığıdır:
refresh sonrası taslak server'dan tekrar kurulur ve publish edilmemiş değişiklikler
kullanıcı fiyatlandırmasını etkilemez.

Bu ekran ayrı SPA/CORS yüzeyi eklemez. Karar 16 sonrasında same-origin form-login
cookie'si UI uygulamasında korunur, yazma istekleri `X-CSRF-TOKEN` taşır ve hem
HTML yolu UI'da hem REST yolları backend'de `ROLE_ADMIN` ile korunur.

## Karar 16 — Fiyat motoru ve MVC arayüzü ayrı deploy edilebilir modüllerdir

**Değişiklik (2026-07-19, branch ayrımı 2026-07-20):** `main` reactor'ü üç
modüldür: saf hesaplama kütüphanesi `nabiz-pricing-engine`, REST/backend uygulaması
`nabiz-app` ve `nabiz-nats-consumer`. `full-stack` branch'i aynı backend kapsamına
çalıştırılabilir Thymeleaf/MVC uygulaması `nabiz-ui` modülünü ekler.

**Fiyat motoru seam'i:** Backend motorun JPA entity'lerini, repository'lerini veya
Spring bean'lerini görmesini istemez. Bu nedenle motorun dış interface'i tek
`PricingEngine.calculate(PricingContext, List<PricingRuleSpec>)` işlemidir.
`PricingRuleSetAdapter`, sıralanmış kalıcı admin tanımlarını string tabanlı stabil
segment/kategori anahtarları ve kimlik değerleri taşıyan immutable specification'lara
dönüştürür. Kural derleme, condition/effect katalogları ve hesaplama motor modülünde;
aktif sürümü okuma, persistence, quote/cache ve admin lifecycle backend'de kalır.
Bağımlılık yalnız `nabiz-app -> nabiz-pricing-engine` yönündedir.

**UI seam'i:** HTML controller'ları, template/static varlıklar, form-login ve
görsel rol ayrımı `nabiz-ui`'a taşındı. Tarayıcı mevcut aynı-origin REST yollarını
kullanmaya devam eder; UI'daki `BackendProxyController` bu istekleri yapılandırılabilir
`nabiz.backend.base-url` üzerinden backend'e iletir. `BackendDtos` ve
`BackendContractRegistry`, kampanya, sepet, admin rapor/sipariş ve fiyat kuralı
istek/yanıtlarını UI'nın sahip olduğu açık REST sözleşmeleri olarak doğrular; ham
proxy taşıması sözleşmesiz değildir. UI repository, JPA entity veya backend servis
sınıfı import etmez. Girişte `GET /api/auth/me` Basic kimlik bilgisiyle
backend tarafından doğrulanır; UI oturumu yalnız sunum erişimini yönetir ve her REST
çağrısında doğrulanmış kimliği backend'e tekrar taşır. `ROLE_ADMIN`/kullanıcı sahipliği
kontrolleri backend'de de uygulanmaya devam eder.

UI browser CSRF korumasını açık tutar. Backend stateless REST yüzeyi olduğundan CSRF
kapalı, HTTP Basic açıktır ve CORS ayrıca açılmamıştır; yalnız UI proxy'si browser'a
same-origin yüzey sunar. Demo kapsamındaki bu Basic credential köprüsünün üretim
sınırı LIMITATIONS §7'de kayıtlıdır.

**Runtime:** UI varsayılan `8081`, backend `8080` portundadır; Compose iç ağında UI
backend'e `http://nabiz-app:8080` ile erişir. İki uygulama ayrı image/process olarak
başlatılır ve bağımsız ölçeklenebilir.

---

- **AppUser** — tek kullanıcı entity'si: `username`/`email` (unique), `name`,
  `passwordHash` (bcrypt), `role` (ROLE_USER/ROLE_ADMIN), `enabled`. Kimlik
  doğrulama, profil ve sepet/sipariş sahipliği aynı kimlikte birleşir (V9).
- **Product** — ürün metadata + F2 kural nitelikleri: `sku` (unique), `name`,
  `category` (`ProductCategory`; sabit DB anahtarı + `tr`/`en` gösterim adları),
  `originCountry` (ISO kodu), `sellerId`/`sellerCode` (düz alan, ayrı
  Seller entity değil), `basePrice` (kampanya-dışı normal fiyat), `cost` (F7;
  basitlik için tek değer — gerçekte Stock/batch bazında olmalı, bkz.
  LIMITATIONS), `active`. Stok ve kampanya fiyatı burada DEĞİL (Karar 1, 4).
- **Stock** — kampanyaya ait stok kovası; hot row. Her kampanyanın bir `Stock`
  satırı vardır (Campaign 1—1 Stock) ve adedi kampanya oluşturmada doğrudan
  belirlenir (A modeli — kaynaktan transfer yok). Satış decrement'i ve sipariş
  iptalinde iade bu satıra gider (Karar 1, 2, 6, 9). Ürünün genel stoğu yoktur.
- **Campaign** — tek ürüne bağlı; zaman penceresi + indirim mekaniği
  (`type` + `discountValue`) taşır; satış fiyatı ürünün `basePrice`'ından anlık
  türetilir (mutlak fiyat saklanmaz — Karar 13) ve kendine ayrılmış bir `Stock`
  kovasına sahiptir (satışta yarışılan tek sayaç).
- **UserMetrics** — kullanıcı başına materialize metrikler: senkron artımlı
  alanlar (`completedOrderCount`, `totalSpent`, `lastCompletedOrderDate`,
  iptal/iade sayaçları...) + gece batch ile hesaplanan pencere/tercih alanları
  (`completedOrderCount30d/90d/365d`, `preferredCategoryId`...). Pricing kuralı
  girdisi (Karar 5, 12).
- **user_assigned_segment** — elle atanan kalıcı segmentler (PREMIUM,
  CORPORATE); `assigned_at`/`expires_at` taşıyabilir (Karar 12).
- **user_segment** — türetilmiş segmentlerin gece batch materializasyonu;
  FIRST_TIME_BUYER senkron silinir (Karar 12).
- **Order / OrderItem** — yalnızca **ödeme anında** oluşan sipariş kaydı (Karar 14);
  sepetteki aktif kalemler tek bir `Order`'a, her `BasketItem` bir `OrderItem`'a
  dönüşür ve fiyat tam bu anda snapshot'lanır (Karar 4). Değişmez ödeme geçmişi;
  F3/F7 buradan okur. `Order` `PAID` doğar (RESERVED sepete taşındı).
- **Basket / BasketItem** — ödenmemiş rezervasyon (Karar 14). Kullanıcı başına tek
  `Basket` (`user_id` unique); `reserve` bir `BasketItem` ekler ve kampanya
  kovasından atomik stok düşer (F1/Karar 6). `BasketItem` tekil fiyat snapshot'ı
  taşımaz; fiyat teklifi bütün aktif sepet için sürümlenir (Karar 5d–5f).
  `status` ACTIVE → EXPIRED (F6 zaman aşımı, stok iade) | CONVERTED (ödendi),
  `createdAt` kalem bazlı 10 dk penceresidir (Karar 9, 14b).
- **Outbox** — sipariş ile aynı transaction'da yazılan olay satırı; `event_id`
  (PK), payload, `published_at`. Relay buradan okuyup NATS'e basar (Karar 8).
- **ProcessedEvents** — tüketici tarafında görülen `event_id`'ler; duplicate
  olayı tespit edip loglamak için (Karar 8).
- **shedlock** — F6 periyodik işinin ve F7 reaper'ının tek-pod kilidi (Karar 9, 11).
- **Report** — asenkron rapor job'ı: `status` (PENDING/RUNNING/COMPLETED/FAILED),
  `processed_count`/`total_count`, `heartbeat_at`, `report_date`, `version`,
  `superseded`. Günde 1 (partial unique index) + açık, versiyonlu regenerate (Karar 11).
- **ReportItem** — ürün başına rapor sonucu; `(report_id, product_id)` unique +
  upsert ile idempotent/resumable yazım (Karar 11).
