package com.caffeine.nabiz.config;

import com.caffeine.nabiz.model.*;
import com.caffeine.nabiz.model.entity.*;
import com.caffeine.nabiz.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

// Demo verisi tohumu (Karar 15). Amac: arayuz bos gorunmesin ve odev savunmasinda
// "1234" parolali user/admin ile hemen giris yapilabilsin.
//
// Iki savunulabilir tercih:
//  1) Parolalar SQL'e hash olarak gomulmez; runtime'da passwordEncoder ile encode
//     edilir. Boylece migration'da acikanamayan bir bcrypt string durmaz.
//  2) Idempotent: yalnizca ilgili tablo bossa yazar. Gercek seed script'i (F3)
//     domain'i doldurmussa demo urunleri tekrar eklemez.
@Component
@ConditionalOnProperty(prefix = "nabiz.demo-data", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements ApplicationRunner {

    private static final String DEMO_USERNAME = "user";
    private static final String DEMO_USER_EMAIL = "user@nabiz.local";

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CampaignRepository campaignRepository;
    private final StockRepository stockRepository;
    private final BasketRepository basketRepository;
    private final OrderRepository orderRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository,
                           ProductRepository productRepository,
                           CampaignRepository campaignRepository,
                           StockRepository stockRepository,
                           BasketRepository basketRepository,
                           OrderRepository orderRepository,
                           PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.campaignRepository = campaignRepository;
        this.stockRepository = stockRepository;
        this.basketRepository = basketRepository;
        this.orderRepository = orderRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppUser demoUser = userRepository.findByUsername(DEMO_USERNAME).orElse(null);

        if (demoUser == null) {
            demoUser = newUser(DEMO_USERNAME, "Demo Kullanici", DEMO_USER_EMAIL,
                    "1234", Role.ROLE_USER);
            userRepository.save(demoUser);
        }

        // Tablo genel olarak dolu olsa da eksik demo hesabi tamamlanir.
        if (userRepository.findByUsername("admin").isEmpty()) {
            userRepository.save(newUser("admin", "Demo Yonetici", "admin@nabiz.local",
                    "1234", Role.ROLE_ADMIN));
        }

        // Urun kontrolu kullanici kontrolunden bagimsizdir: kullanicilar mevcutken
        // katalog bosaltilmissa bir sonraki baslangicta urunler yine olusur.
        if (productRepository.count() == 0) {
            initialProduct(demoUser);
        }
    }

    private AppUser newUser(String username, String name, String email,
                            String rawPassword, Role role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setEnabled(true);
        return u;
    }

    // Katalog bossa tek seferde 50 farkli demo urunu olusturur. Ilk iki urune
    // kampanya eklenmesi, uygulama acilir acilmaz vitrin ve formun test edilmesini
    // saglar; kalan 48 urun kampanya formundan secilmeye hazirdir.
    private void initialProduct(AppUser user) {
        Instant now = Instant.now();

        ProductSeed[] catalog = {
                new ProductSeed("Filtre Kahve 1 kg", ProductCategory.COFFEE), new ProductSeed("Paslanmaz Termos Kupa", ProductCategory.ACCESSORY),
                new ProductSeed("Kablosuz Kulaklık", ProductCategory.ELECTRONICS), new ProductSeed("Akıllı Saat", ProductCategory.ELECTRONICS),
                new ProductSeed("Mekanik Klavye", ProductCategory.ELECTRONICS), new ProductSeed("Ergonomik Mouse", ProductCategory.ELECTRONICS),
                new ProductSeed("Taşınabilir Hoparlör", ProductCategory.ELECTRONICS), new ProductSeed("USB-C Şarj Adaptörü", ProductCategory.ELECTRONICS),
                new ProductSeed("Dizüstü Bilgisayar Standı", ProductCategory.OFFICE), new ProductSeed("Gürültü Önleyici Kulaklık", ProductCategory.ELECTRONICS),
                new ProductSeed("Pamuklu Basic Tişört", ProductCategory.CLOTHING), new ProductSeed("Kapüşonlu Sweatshirt", ProductCategory.CLOTHING),
                new ProductSeed("Günlük Spor Ayakkabı", ProductCategory.CLOTHING), new ProductSeed("Su Geçirmez Mont", ProductCategory.CLOTHING),
                new ProductSeed("Deri Kartlık", ProductCategory.ACCESSORY), new ProductSeed("Polarize Güneş Gözlüğü", ProductCategory.ACCESSORY),
                new ProductSeed("Çelik Matara 750 ml", ProductCategory.SPORTS), new ProductSeed("Yoga Matı", ProductCategory.SPORTS),
                new ProductSeed("Direnç Bandı Seti", ProductCategory.SPORTS), new ProductSeed("Ayarlanabilir Dambıl", ProductCategory.SPORTS),
                new ProductSeed("Organik Yeşil Çay", ProductCategory.FOOD), new ProductSeed("Bitter Çikolata Paketi", ProductCategory.FOOD),
                new ProductSeed("Fındık Ezmesi", ProductCategory.FOOD), new ProductSeed("Granola Karışımı", ProductCategory.FOOD),
                new ProductSeed("Zeytinyağı 1 lt", ProductCategory.FOOD), new ProductSeed("Döküm Tava 26 cm", ProductCategory.KITCHEN),
                new ProductSeed("Şef Bıçağı", ProductCategory.KITCHEN), new ProductSeed("Cam Saklama Kabı Seti", ProductCategory.KITCHEN),
                new ProductSeed("French Press 600 ml", ProductCategory.KITCHEN), new ProductSeed("Hassas Mutfak Terazisi", ProductCategory.KITCHEN),
                new ProductSeed("Bambu Masa Lambası", ProductCategory.HOME), new ProductSeed("Pamuklu Nevresim Takımı", ProductCategory.HOME),
                new ProductSeed("Dekoratif Duvar Saati", ProductCategory.HOME), new ProductSeed("Aromaterapi Difüzörü", ProductCategory.HOME),
                new ProductSeed("Robot Süpürge Filtresi", ProductCategory.HOME), new ProductSeed("Çizgili Defter", ProductCategory.STATIONERY),
                new ProductSeed("Dolma Kalem", ProductCategory.STATIONERY), new ProductSeed("Masaüstü Planlayıcı", ProductCategory.STATIONERY),
                new ProductSeed("Renkli Marker Seti", ProductCategory.STATIONERY), new ProductSeed("Kanvas Kalemlik", ProductCategory.STATIONERY),
                new ProductSeed("Ahşap Yapboz", ProductCategory.TOYS), new ProductSeed("Strateji Kutu Oyunu", ProductCategory.TOYS),
                new ProductSeed("Yapı Blokları Seti", ProductCategory.TOYS), new ProductSeed("Uzaktan Kumandalı Araba", ProductCategory.TOYS),
                new ProductSeed("Çocuk Boyama Seti", ProductCategory.TOYS), new ProductSeed("Güneş Koruyucu Krem", ProductCategory.PERSONAL_CARE),
                new ProductSeed("Doğal El Sabunu", ProductCategory.PERSONAL_CARE), new ProductSeed("Şarjlı Diş Fırçası", ProductCategory.PERSONAL_CARE),
                new ProductSeed("Saç Bakım Serumu", ProductCategory.PERSONAL_CARE), new ProductSeed("Seyahat Bakım Çantası", ProductCategory.PERSONAL_CARE)
        };
        String[] origins = {"TR", "DE", "IT", "JP", "KR"};
        List<Product> products = new ArrayList<>(catalog.length);

        for (int i = 0; i < catalog.length; i++) {
            BigDecimal basePrice = new BigDecimal("79.0000")
                    .add(new BigDecimal("23.5000").multiply(BigDecimal.valueOf(i)));
            BigDecimal cost = basePrice.multiply(new BigDecimal("0.6000"));
            Product product = newProduct(
                    "DEMO-%03d".formatted(i + 1), catalog[i].name(),
                    catalog[i].category(), basePrice, cost);
            product.setDescription(catalog[i].name() + " için demo katalog ürünü");
            product.setOriginCountry(origins[i % origins.length]);
            product.setSellerId("SATICI-%02d".formatted((i % 5) + 1));
            products.add(product);
        }
        productRepository.saveAll(products);

        Product coffee = products.get(0);
        Product mug = products.get(1);

        Campaign coffeeCamp = newCampaign(coffee, "Kahve Gunu %20", CampaignType.PERCENTAGE_DISCOUNT,
                new BigDecimal("20.0000"), now.minus(1, ChronoUnit.DAYS), now.plus(7, ChronoUnit.DAYS));
        Campaign mugCamp = newCampaign(mug, "Kupa Sabit Fiyat", CampaignType.FIXED_PRICE,
                new BigDecimal("129.0000"), now.minus(1, ChronoUnit.DAYS), now.plus(7, ChronoUnit.DAYS));
        coffeeCamp.setDescription("Filtre kahvede yedi gün geçerli yüzde 20 indirim");
        mugCamp.setDescription("Termos kupada yedi gün geçerli sabit fiyat");
        campaignRepository.save(coffeeCamp);
        campaignRepository.save(mugCamp);

        stockRepository.save(newStock(coffeeCamp, 50));
        stockRepository.save(newStock(mugCamp, 30));

        // Gecmis (odenmis) siparis: admin siparis ekraninda gorunsun.
        Order order = new Order();
        order.setUser(user);
        order.setStatus(OrderStatus.PAID);
        order.setTotalAmount(new BigDecimal("400.0000"));
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProduct(coffee);
        item.setCampaign(coffeeCamp);
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("200.0000"));   // %20 indirimli birim fiyat
        item.setBasePrice(coffee.getBasePrice());
        item.setCampaignPrice(new BigDecimal("200.0000"));
        item.setCampaignName(coffeeCamp.getName());
        item.setCampaignType(coffeeCamp.getType());
        item.setDiscountValue(coffeeCamp.getDiscountValue());
        order.getItems().add(item);
        orderRepository.save(order);

        // Sepette 1 ACTIVE kalem: sepet ekrani bos kalmasin.
        Basket basket = new Basket();
        basket.setUser(user);
        BasketItem basketItem = new BasketItem();
        basketItem.setBasket(basket);
        basketItem.setProduct(mug);
        basketItem.setCampaign(mugCamp);
        basketItem.setQuantity(1);
        basketItem.setStatus(BasketItemStatus.ACTIVE);
        basket.getItems().add(basketItem);
        basketRepository.save(basket);
    }

    private Product newProduct(String code, String name, ProductCategory category,
                               BigDecimal basePrice, BigDecimal cost) {
        Product p = new Product();
        p.setCode(code);
        p.setName(name);
        p.setCategory(category);
        p.setBasePrice(basePrice);
        p.setCost(cost);
        p.setActive(true);
        return p;
    }

    private Campaign newCampaign(Product product, String name, CampaignType type,
                                 BigDecimal discountValue, Instant startsAt, Instant endsAt) {
        Campaign c = new Campaign();
        c.setProduct(product);
        c.setName(name);
        c.setType(type);
        c.setDiscountValue(discountValue);
        c.setStartsAt(startsAt);
        c.setEndsAt(endsAt);
        return c;
    }

    private Stock newStock(Campaign campaign, int remaining) {
        Stock s = new Stock();
        s.setCampaign(campaign);
        s.setRemaining(remaining);
        return s;
    }

    private record ProductSeed(String name, ProductCategory category) {
    }
}
