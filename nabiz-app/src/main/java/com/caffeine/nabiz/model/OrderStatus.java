package com.caffeine.nabiz.model;

// RESERVED (stok dusuldu, odeme bekliyor) → PAID | CANCELLED.
// F6: 10 dk icinde PAID olmayan RESERVED iptal edilir, stok iade edilir.
public enum OrderStatus {
    RESERVED,
    PAID,
    CANCELLED
}
