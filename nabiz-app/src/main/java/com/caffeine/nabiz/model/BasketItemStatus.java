package com.caffeine.nabiz.model;

// Sepet kaleminin yasam dongusu (Karar 14b). Eski Order RESERVED/CANCELLED
// akisinin sepete tasinmis hali: rezervasyon artik kalem duzeyinde yasar.
public enum BasketItemStatus {
    ACTIVE,     // stok rezerve edildi, odeme bekliyor
    EXPIRED,    // F6: 10 dk gecti, adet kampanya kovasina iade edildi
    CONVERTED   // odendi, OrderItem'a donustu
}
