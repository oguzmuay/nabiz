# Backend Mülakat Ödevi — "Nabız" Hızlı Satış Platformu

## Senaryo

Sınırlı stoklu ürünlerin kısa süreli kampanyalarla satıldığı bir platformun çekirdek servisini geliştiriyorsunuz. Sistem üretimde **birden fazla instance (pod)** olarak çalışacak ve diğer servislerle **NATS** üzerinden haberleşecek.

**Kampanya nedir?** Bir ürünün, belirli bir zaman aralığında, özel bir fiyatla ve kendine ayrılmış sınırlı bir stokla satışa çıkarılmış halidir ("bugün 14:00'te 500 adet kulaklık %60 indirimle" gibi). Ürünün genel stoğu ne olursa olsun, yarışılan şey kampanyaya ayrılan o sınırlı adettir. Satış her zaman bir kampanya üzerinden yapılır.

**Trafik profili — sistemin asıl derdi:** Kampanya açıldığı anda, aynı kampanyanın son adetlerine saniyeler içinde binlerce eşzamanlı sipariş denemesi gelir; burada ölçülen hız değil **doğruluktur** (stok eksiye düşmesin, aynı adet iki kişiye satılmasın). Kampanya dışı zamanlarda ise vitrin çok yoğun okunur ama verisi nadiren değişir. Tasarımınız bu iki farklı yük profilini birlikte gözetmeli.

## Alan Modeli

Müşteri, ürün, kampanya, sipariş ve sipariş kalemleri arasındaki ilişkileri siz kurgulayacaksınız. Tek şart: bir siparişin birden fazla kalemi olabilir ve her kalem, bir kampanya üzerinden satılan bir ürüne işaret eder. Modeli genişletmek serbest — ama her ek alanın/tablonun bir gerekçesi olmalı.

## Fonksiyonel Beklentiler

**F1 — Sipariş oluşturma:** Bir müşteri, aktif bir kampanyadaki üründen sipariş verebilir. Stok asla eksiye düşmemeli, hiçbir ürün iki kez satılmamalı. Bu garanti, servisin kaç instance çalıştığından bağımsız olmalı.

**F2 — Fiyatlandırma:** Sipariş tutarı; müşteri segmenti, kampanya tipi ve sepet içeriğine göre değişen kurallarla hesaplanır. Şu an 3 kural var, ama ürün ekibi "her hafta yeni kural gelebilir, mevcut kodu değiştirmeden ekleyebilmeliyiz" diyor. Kuralların ne olduğunu siz belirleyin; önemli olan yapının bu talebi karşılaması.

**F3 — Sipariş listeleme:** `GET /orders?customerId=...` — müşterinin siparişlerini kalemleri, ürün bilgileri ve kampanya adlarıyla birlikte döner. **Performans bütçesi:** repoda vereceğimiz seed script ile oluşan veri setinde (50k sipariş, sipariş başına ~5 kalem) bu endpoint p95 < 200ms olmalı ve veritabanına giden sorgu sayısı sipariş sayısından bağımsız olmalı. Bunu nasıl doğruladığınızı gösterin.

**F4 — Kampanya vitrini:** `GET /campaigns/active` çok sık çağrılır, verisi nadiren değişir. Ancak bir kampanyanın stoğu bittiğinde vitrinde "tükendi" olarak görünmesi 5 saniyeden uzun sürmemeli. Bu iki gereksinimi birlikte çözün.

**F5 — Sipariş olayları:** Başarılı her sipariş, diğer servislerin tüketmesi için NATS'e bir olay olarak yayınlanır. Kritik kısıt: **veritabanına yazılmış ama yayınlanmamış (veya tam tersi) sipariş olmamalı.** Sistem çökse, NATS erişilemez olsa bile bu tutarlılık korunmalı. Ayrıca aynı olayı iki kez alan bir tüketicinin sistemi bozmayacağını varsayamayız — bunu yayın tarafında nasıl ele aldığınızı açıklayın. Tüketici tarafı için tam bir servis beklemiyoruz: olayları dinleyen, daha önce işlediği bir olay tekrar geldiğinde bunu fark edip loglayan basit bir consumer yeterli. Bunun aynı uygulama içinde bir bileşen mi, ayrı bir küçük servis mi olacağı sizin kararınız.

**F6 — Süresi dolan rezervasyonlar:** Ödemesi 10 dakika içinde tamamlanmayan siparişler iptal edilip stok iade edilir. Bu iş periyodik çalışır — ama servisin 5 pod'u varken bu işin **aynı anda yalnızca bir pod'da** çalışması gerekir. Çözümünüz pod'lardan biri öldüğünde işin sahipsiz kalmamasını da garanti etmeli.

**F7 — Gün sonu raporu:** Bir admin endpoint'i, o günün tüm siparişleri için ürün bazında satış özetini üretir. Hesaplama ürün başına maliyetli bir zenginleştirme adımı içeriyor (bunu 50-100ms'lik yapay bir gecikmeyle simüle edin). 500 farklı ürün için rapor 10 saniyenin altında dönmeli. Sıralı çalışan naif çözüm ~50 saniye sürer; farkı siz kapatacaksınız. Zenginleştirme adımlarından biri hata verirse raporun tamamı çökmemeli.

## Fonksiyonel Olmayan Kısıtlar

- Java 17+, Spring Boot 3.x, ilişkisel bir veritabanı (PostgreSQL tercih edilir), NATS (docker-compose ile ayağa kalkmalı).
- `docker-compose up` + tek komutla uygulama çalışır durumda olmalı. Seed script dahil.
- F1, F5 ve F7'nin kritik davranışları **testle kanıtlanmalı.** Özellikle F1 için eşzamanlılığı gerçekten test eden bir senaryo bekliyoruz — "100 thread aynı anda son 10 stoğa saldırırsa ne olur?" sorusunun cevabı yeşil bir test olmalı.
- Kod tabanı, F2'deki gibi "değişime açık, değiştirmeye kapalı" ilkesini genel olarak yansıtmalı. Bunu değerlendirirken sınıf sorumluluklarına ve bağımlılık yönlerine bakacağız.

## Teslimat

Repo'nuzda şunlar bulunmalı:

1. **Çalışan kod + testler.**
2. **`DECISIONS.md`** — En az 5 tasarım kararı için: neyi seçtiniz, hangi alternatifleri değerlendirdiniz, neden elediniz, hangi trade-off'u kabul ettiniz. "X kullandım çünkü yaygın" tarzı gerekçeler geçersizdir. Örneğin F1'deki tutarlılık garantisini sağlamanın en az iki farklı yolu var; hangisini neden seçtiğinizi, diğerinin hangi yük profilinde daha iyi olacağını yazın.
3. **`AI-USAGE.md`** — AI araçlarını kullanmanız serbest ve beklenen bir şey. Ancak: nerede kullandınız, ürettiği neyi **reddettiniz veya düzelttiniz**, doğruluğunu nasıl teyit ettiniz? "AI hiç hata yapmadı" yazan bir doküman, aracı sorgulamadan kullandığınız izlenimi verir.
4. **Anlamlı commit geçmişi** — Tek bir "initial commit" ile gelen dev bir kod bloğu değil, düşünce sürecinizi yansıtan adımlar görmek istiyoruz.
5. **`LIMITATIONS.md`** — Bilinçli olarak yapmadığınız veya basitleştirdiğiniz en az 3 şey ve üretime giderken ne yapardınız. Sınırlarını bilmeyen çözümden, sınırlarını bilen çözümü daha değerli buluyoruz.

## Sizin Dokunuşunuz

Yukarıdaki gereksinimlerde **yazmayan** ama bu sistemin üretimde başına geleceğini düşündüğünüz bir problemi seçin, çözün ve `DECISIONS.md`'de "Benim eklemem" başlığı altında anlatın. Bu bölüm, ödevin en çok konuşacağımız kısmı olacak. Herkesin aklına gelen ilk şeyi değil, sizin tecrübenizi yansıtan bir şeyi görmek istiyoruz.

## Savunma Seansı

Teslimden sonra 60-90 dakikalık canlı bir oturum yapılacak. Bu oturumda:

- Kodunuzun rastgele seçilen bölümlerini satır satır açıklamanız,
- Bazı gereksinimleri **oturum sırasında canlı olarak değiştirmeniz** (örn. "F6'daki süreyi kampanya bazında konfigüre edilebilir yapın"),

Kodun her satırından sorumlusunuz — kim veya ne yazmış olursa olsun.

## Süre

Efor beklentimiz ~2-3 tam gün. Her şeyi mükemmel yapmaya çalışmayın; neyi derinlemesine, neyi bilinçli olarak yüzeysel yaptığınızı belgeleyin.
