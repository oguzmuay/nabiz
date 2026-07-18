package com.caffeine.nabiz.model;

// Uygulama rolleri (demo arayuzu - Karar 15). Deger dogrudan Spring Security
// authority'si olarak kullanilir; bu yuzden 'ROLE_' onekiyle saklanir. Boylece
// hasRole('ADMIN') kontrolu (Spring bunu ROLE_ADMIN'e cevirir) dogru eslesir.
public enum Role {
    ROLE_USER,
    ROLE_ADMIN
}
