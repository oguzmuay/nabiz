package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.CampaignNotActiveException;
import com.caffeine.nabiz.exception.InsufficientStockException;
import com.caffeine.nabiz.model.Basket;
import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.dto.BasketItemRow;
import com.caffeine.nabiz.repository.BasketItemRepository;
import com.caffeine.nabiz.repository.BasketRepository;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.StockRepository;
import com.caffeine.nabiz.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

// Sepet akisinin cekirdegi (Karar 14). reserve F1/Karar 6 ile bagli; pay ve
// getBasket sonraki adimda gelecek.
@Service
public class BasketService {

    // Senaryonun tanimi geregi reserve tek adet rezerve eder ("bir adet"); kova
    // dusumu yine :quantity ile calisir, burada q=1.
    private static final int RESERVE_QUANTITY = 1;

    private final CampaignRepository campaignRepository;
    private final StockRepository stockRepository;
    private final BasketRepository basketRepository;
    private final BasketItemRepository basketItemRepository;
    private final UserRepository userRepository;

    public BasketService(CampaignRepository campaignRepository,
                         StockRepository stockRepository,
                         BasketRepository basketRepository,
                         BasketItemRepository basketItemRepository,
                         UserRepository userRepository) {
        this.campaignRepository = campaignRepository;
        this.stockRepository = stockRepository;
        this.basketRepository = basketRepository;
        this.basketItemRepository = basketItemRepository;
        this.userRepository = userRepository;
    }

    // F1 (Karar 6, 14a): kampanya kovasindan kosullu atomic stok dusumu + ACTIVE
    // BasketItem, tek transaction. Dogruluk uygulama kodunda degil DB'nin kosullu
    // update'inde: iki pod ayni son adede saldirsa bile "remaining >= :q" satir
    // kilidiyle serilesir, kova eksiye dusmez.
    @Transactional
    public void reserve(Long userId, Long campaignId) {
        // Kampanyayi okuruz: urun referansi + zaman penceresi buradan gelir. Bunlar
        // yarisilan veri DEGIL; yarisilan tek sey stok kovasi (asagidaki atomic update).
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new EntityNotFoundException("Kampanya bulunamadi: " + campaignId));

        // Zaman penceresi eszamanlilik-kritik degil: pencere iki pod'da ayni gorunur,
        // sinirdaki mikro-yaris onemsiz. Bu yuzden burada okuma-kontrol yeterli;
        // DB kisitina yaslanan tek sey stok (asagida).
        Instant now = Instant.now();
        if (now.isBefore(campaign.getStartsAt()) || now.isAfter(campaign.getEndsAt())) {
            throw new CampaignNotActiveException(campaignId);
        }

        // ---- F1 CEKIRDEGI ----
        // Tek round-trip kosullu update. affected == 0 => kosul (remaining >= q)
        // tutmadi => stok yetmedi.
        int reserved = stockRepository.decrementIfAvailable(campaignId, RESERVE_QUANTITY);
        if (reserved == 0) {
            throw new InsufficientStockException(campaignId);
        }

        // Stok dusuldu; rezervasyonu kalici kil. Ayni transaction icinde oldugu icin
        // BasketItem yazimi patlarsa stok dusumu de geri alinir => stok kacagi yok.
        Basket basket = basketRepository.findByUserId(userId)
                .orElseGet(() -> createBasket(userId));

        BasketItem item = new BasketItem();
        item.setBasket(basket);
        item.setProduct(campaign.getProduct());
        item.setCampaign(campaign);
        item.setQuantity(RESERVE_QUANTITY);
        item.setStatus(BasketItemStatus.ACTIVE);
        basketItemRepository.save(item);
    }

    // Kullanici basina tek sepet (Karar 14c). Ilk reserve'de olusur, sonra yeniden
    // kullanilir. getReferenceById DB'ye gitmeden lazy proxy verir (yalnizca FK'yi yazariz).
    private Basket createBasket(Long userId) {
        Basket basket = new Basket();
        basket.setUser(userRepository.getReferenceById(userId));
        return basketRepository.save(basket);
    }

    public void pay(Long userId) {
    }

    @Transactional(readOnly = true)
    public List<BasketItemRow> getBasket(Long userId) {
        return basketItemRepository.findItemsByUserAndStatus(userId, BasketItemStatus.ACTIVE);
    }
}
