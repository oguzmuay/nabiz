package com.caffeine.nabiz.model;

// Order yalnizca odeme aninda olusur (Karar 14): PAID dogar. Rezervasyon/iptal
// akisi Basket'e tasindi (bkz. BasketItemStatus). CANCELLED odeme sonrasi olasi
// iade/ret icin durur; RESERVED artik sepet akisinda kullanilmaz.
public enum OrderStatus {
    RESERVED,
    PAID,
    CANCELLED
}
