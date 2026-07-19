package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.CampaignNotActiveException;
import com.caffeine.nabiz.exception.InsufficientStockException;
import com.caffeine.nabiz.model.Basket;
import com.caffeine.nabiz.model.BasketItem;
import com.caffeine.nabiz.model.BasketItemStatus;
import com.caffeine.nabiz.model.BasketQuote;
import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.model.Order;
import com.caffeine.nabiz.model.OrderAdjustment;
import com.caffeine.nabiz.model.OrderItem;
import com.caffeine.nabiz.model.OrderStatus;
import com.caffeine.nabiz.model.Outbox;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.model.dto.OrderCreatedEvent;
import com.caffeine.nabiz.model.dto.PricingCalculation;
import com.caffeine.nabiz.pricing.PricingLine;
import com.caffeine.nabiz.service.PricingService;
import com.caffeine.nabiz.repository.BasketItemRepository;
import com.caffeine.nabiz.repository.BasketQuoteRepository;
import com.caffeine.nabiz.repository.BasketRepository;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.OrderRepository;
import com.caffeine.nabiz.repository.OutboxRepository;
import com.caffeine.nabiz.repository.StockRepository;
import com.caffeine.nabiz.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BasketService {

    // Senaryonun tanimi geregi reserve tek adet rezerve eder ("bir adet"); kova
    // dusumu yine :quantity ile calisir, burada q=1.
    private static final int RESERVE_QUANTITY = 1;

    private final CampaignRepository campaignRepository;
    private final StockRepository stockRepository;
    private final BasketRepository basketRepository;
    private final BasketItemRepository basketItemRepository;
    private final BasketQuoteRepository basketQuoteRepository;
    private final UserRepository userRepository;
    private final PricingService pricingService;
    private final OrderRepository orderRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public BasketService(CampaignRepository campaignRepository,
                         StockRepository stockRepository,
                         BasketRepository basketRepository,
                         BasketItemRepository basketItemRepository,
                         BasketQuoteRepository basketQuoteRepository,
                         UserRepository userRepository,
                         PricingService pricingService,
                         OrderRepository orderRepository,
                         OutboxRepository outboxRepository,
                         ObjectMapper objectMapper) {
        this.campaignRepository = campaignRepository;
        this.stockRepository = stockRepository;
        this.basketRepository = basketRepository;
        this.basketItemRepository = basketItemRepository;
        this.basketQuoteRepository = basketQuoteRepository;
        this.userRepository = userRepository;
        this.pricingService = pricingService;
        this.orderRepository = orderRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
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

        int reserved = stockRepository.decrementIfAvailable(campaignId, RESERVE_QUANTITY);
        if (reserved == 0) { // Tek round-trip kosullu update. affected == 0 => kosul (remaining >= q) tutmadi => stok yetmedi.
            throw new InsufficientStockException(campaignId);
        }

        Basket basket = basketRepository.findByUserId(userId)
                .orElseGet(() -> createBasket(userId));

        BasketItem item = new BasketItem();
        item.setBasket(basket);
        item.setProduct(campaign.getProduct());
        item.setCampaign(campaign);
        item.setQuantity(RESERVE_QUANTITY);
        item.setStatus(BasketItemStatus.ACTIVE);
        basketItemRepository.save(item);

        // T2.6/T2.7: yeni kalem bütün ACTIVE sepeti fiyatlandırır; revizyon ve
        // kalıcı quote stok/kalem ile aynı transaction'dadır. Runtime kural hatası
        // sessizce atlanmaz ve transaction'ın tamamını rollback eder.
        long pricingRevision = basket.advancePricingRevision();
        BasketPricingSnapshot snapshot = pricingSnapshot(userId, basket.getId());
        PricingCalculation calculation = pricingService.calculateVersioned(
                snapshot.context());
        BasketQuote quote = new BasketQuote(
                basket,
                pricingRevision,
                calculation.ruleSetVersionId(),
                calculation.result().initialTotal(),
                calculation.result().finalTotal());
        Map<Long, BasketItem> itemsById = snapshot.items().stream()
                .collect(Collectors.toMap(BasketItem::getId, Function.identity()));
        snapshot.context().lines().forEach(line -> quote.addLine(
                itemsById.get(line.id()),
                line.initialTotal(),
                calculation.result().lineTotals().get(line.id())));
        for (int index = 0; index < calculation.result().adjustments().size(); index++) {
            var adjustment = calculation.result().adjustments().get(index);
            quote.addAdjustment(
                    index,
                    adjustment.ruleName(),
                    adjustment.scope(),
                    adjustment.lineId() == null ? null : itemsById.get(adjustment.lineId()),
                    adjustment.amount(),
                    adjustment.resultingAmount());
        }
        basketQuoteRepository.save(quote);
    }

    // Kullanici basina tek sepet (Karar 14c). Ilk reserve'de olusur, sonra yeniden
    // kullanilir. getReferenceById DB'ye gitmeden lazy proxy verir (yalnizca FK'yi yazariz).
    private Basket createBasket(Long userId) {
        Basket basket = new Basket();
        basket.setUser(userRepository.getReferenceById(userId));
        return basketRepository.save(basket);
    }

    private BasketPricingSnapshot pricingSnapshot(Long userId, Long basketId) {
        EnumSet<Segment> segments = EnumSet.noneOf(Segment.class);
        segments.addAll(userRepository.findAssignedSegments(userId));
        segments.addAll(userRepository.findDerivedSegments(userId));

        List<BasketItem> items = basketItemRepository
                .findItemsForPricing(basketId, BasketItemStatus.ACTIVE);
        List<PricingLine> lines = items.stream()
                .map(item -> new PricingLine(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProduct().getCategory().name(),
                        item.getCampaign().getId(),
                        item.getQuantity(),
                        campaignUnitPrice(item.getCampaign())))
                .toList();
        Set<String> segmentKeys = segments.stream().map(Enum::name).collect(Collectors.toUnmodifiableSet());
        return new BasketPricingSnapshot(new PricingContext(segmentKeys, lines), items);
    }

    private BigDecimal campaignUnitPrice(Campaign campaign) {
        BigDecimal basePrice = campaign.getProduct().getBasePrice();
        BigDecimal price = switch (campaign.getType()) {
            case PERCENTAGE_DISCOUNT -> basePrice.multiply(
                    BigDecimal.ONE.subtract(campaign.getDiscountValue().movePointLeft(2)));
            case FIXED_DISCOUNT -> basePrice.subtract(campaign.getDiscountValue()).max(BigDecimal.ZERO);
            case FIXED_PRICE -> campaign.getDiscountValue();
        };
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private record BasketPricingSnapshot(PricingContext context, List<BasketItem> items) {
    }

    @Transactional
    public void pay(Long userId) {
        Basket basket = basketRepository.findByUserId(userId)
                .orElseThrow(() -> new EntityNotFoundException("Sepet bulunamadı: " + userId));
        BasketQuote quote = basketQuoteRepository.findCurrentByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Güncel fiyat teklifi bulunamadı"));
        List<BasketItem> activeItems = basketItemRepository
                .findItemsForPricing(basket.getId(), BasketItemStatus.ACTIVE);
        Map<Long, BasketItem> activeById = activeItems.stream()
                .collect(Collectors.toMap(BasketItem::getId, Function.identity()));
        if (activeItems.size() != quote.getLines().size()
                || quote.getLines().stream().anyMatch(line -> !activeById.containsKey(line.getBasketItem().getId()))) {
            throw new IllegalStateException("Fiyat teklifi aktif sepetle uyuşmuyor");
        }

        Order order = new Order();
        order.setUser(basket.getUser());
        order.setStatus(OrderStatus.PAID);
        order.setTotalAmount(quote.getFinalTotal());
        quote.getLines().forEach(line -> {
            BasketItem basketItem = activeById.get(line.getBasketItem().getId());
            OrderItem orderItem = new OrderItem();
            orderItem.setOrder(order);
            orderItem.setProduct(basketItem.getProduct());
            orderItem.setCampaign(basketItem.getCampaign());
            orderItem.setQuantity(basketItem.getQuantity());
            orderItem.setUnitPrice(line.getFinalTotal().divide(
                    BigDecimal.valueOf(basketItem.getQuantity()), 4, RoundingMode.HALF_UP));
            orderItem.setBasePrice(basketItem.getProduct().getBasePrice());
            orderItem.setCampaignPrice(line.getInitialTotal().divide(
                    BigDecimal.valueOf(basketItem.getQuantity()), 4, RoundingMode.HALF_UP));
            orderItem.setCampaignName(basketItem.getCampaign().getName());
            orderItem.setCampaignType(basketItem.getCampaign().getType());
            orderItem.setDiscountValue(basketItem.getCampaign().getDiscountValue());
            order.getItems().add(orderItem);
            basketItem.setStatus(BasketItemStatus.CONVERTED);
        });
        quote.getAdjustments().stream()
                .filter(adjustment -> adjustment.getScope() == com.caffeine.nabiz.pricing.AdjustmentScope.BASKET)
                .forEach(adjustment -> order.getAdjustments().add(new OrderAdjustment(
                        order,
                        order.getAdjustments().size(),
                        adjustment.getRuleName(),
                        adjustment.getAmount(),
                        adjustment.getResultingAmount())));
        basket.advancePricingRevision();
        // IDENTITY id ve DB-clock created_at bu save'de atanir; olay bunlari tasir.
        orderRepository.save(order);
        enqueueOrderCreatedEvent(order);
    }

    private void enqueueOrderCreatedEvent(Order order) {
        //Entity icinde ve payload icinde ayni eventId kullanabilmek icin Entity'nin persist aninda
        //auto sekilde UUID uretmesini saglamiyoruz ve direkt olarak kendimiz UUID uretip ikisine veriyoruz
        //bu islem consumer icinde de-duplication icin zorunlu bir durum.
        UUID eventId = UUID.randomUUID();
        OrderCreatedEvent event = new OrderCreatedEvent(
                eventId,
                order.getId(),
                order.getUser().getId(),
                order.getTotalAmount(),
                order.getCreatedAt());
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Siparis olayi serialize edilemedi: orderId=" + order.getId(), exception);
        }
        outboxRepository.save(new Outbox(eventId, order.getId(), payload));
    }
}
