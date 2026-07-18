package com.caffeine.nabiz.config;

import com.caffeine.nabiz.model.*;
import com.caffeine.nabiz.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Demo verisi tohumu (Karar 15). Amac: arayuz bos gorunmesin ve odev savunmasinda
// "1234" parolali user/admin ile hemen giris yapilabilsin.
//
// Iki savunulabilir tercih:
//  1) Parolalar SQL'e hash olarak gomulmez; runtime'da passwordEncoder ile encode
//     edilir. Boylece migration'da acikanamayan bir bcrypt string durmaz.
//  2) Idempotent: yalnizca ilgili tablo bossa yazar. Gercek seed script'i (F3)
//     domain'i doldurmussa demo urunleri tekrar eklemez.
@Component
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final CampaignRepository campaignRepository;
    private final StockRepository stockRepository;
    private final BasketRepository basketRepository;
    private final OrderRepository orderRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository,
                           CustomerRepository customerRepository,
                           ProductRepository productRepository,
                           CampaignRepository campaignRepository,
                           StockRepository stockRepository,
                           BasketRepository basketRepository,
                           OrderRepository orderRepository,
                           PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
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
        // Kullanicilar zaten varsa hicbir sey yapma (idempotent).
        if (userRepository.count() > 0) {
            return;
        }

        // 'user' bir musteriye baglanir; 'admin' baglanmaz (musteri degil).
        Customer demoCustomer = new Customer();
        demoCustomer.setName("Demo Kullanici");
        demoCustomer.setEmail("user@nabiz.local");
        customerRepository.save(demoCustomer);

        userRepository.save(newUser("user", "1234", Role.ROLE_USER, demoCustomer));
        userRepository.save(newUser("admin", "1234", Role.ROLE_ADMIN, null));

        // Domain zaten doluysa (gercek seed) demo urunleri ekleme.
        if (productRepository.count() == 0) {
            seedDemoDomain(demoCustomer);
        }
    }

    private AppUser newUser(String username, String rawPassword, Role role, Customer customer) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setEnabled(true);
        u.setCustomer(customer);
        return u;
    }

    // Ekranlarin bos kalmamasi icin minimal katalog: 2 urun + kampanya + kova,
    // musteri icin 1 gecmis siparis ve sepette 1 ACTIVE kalem.
    private void seedDemoDomain(Customer customer) {
        Instant now = Instant.now();

        Product coffee = newProduct("KAHVE-01", "Filtre Kahve 1kg", "Kahve",
                new BigDecimal("250.0000"), new BigDecimal("140.0000"));
        Product mug = newProduct("KUPA-01", "Termos Kupa", "Aksesuar",
                new BigDecimal("180.0000"), new BigDecimal("90.0000"));
        productRepository.save(coffee);
        productRepository.save(mug);

        Campaign coffeeCamp = newCampaign(coffee, "Kahve Gunu %20", CampaignType.PERCENTAGE_DISCOUNT,
                new BigDecimal("20.0000"), now.minus(1, ChronoUnit.DAYS), now.plus(7, ChronoUnit.DAYS));
        Campaign mugCamp = newCampaign(mug, "Kupa Sabit Fiyat", CampaignType.FIXED_PRICE,
                new BigDecimal("129.0000"), now.minus(1, ChronoUnit.DAYS), now.plus(7, ChronoUnit.DAYS));
        campaignRepository.save(coffeeCamp);
        campaignRepository.save(mugCamp);

        stockRepository.save(newStock(coffeeCamp, 50));
        stockRepository.save(newStock(mugCamp, 30));

        // Gecmis (odenmis) siparis: admin siparis ekraninda gorunsun.
        Order order = new Order();
        order.setCustomer(customer);
        order.setStatus(OrderStatus.PAID);
        order.setCreatedAt(now.minus(2, ChronoUnit.HOURS));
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
        basket.setCustomer(customer);
        basket.setCreatedAt(now);
        BasketItem basketItem = new BasketItem();
        basketItem.setBasket(basket);
        basketItem.setProduct(mug);
        basketItem.setCampaign(mugCamp);
        basketItem.setQuantity(1);
        basketItem.setStatus(BasketItemStatus.ACTIVE);
        basketItem.setCreatedAt(now);
        basket.getItems().add(basketItem);
        basketRepository.save(basket);
    }

    private Product newProduct(String code, String name, String category, BigDecimal basePrice, BigDecimal cost) {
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
}
