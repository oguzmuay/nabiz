package com.caffeine.nabiz.model;

// Kampanya fiyatinin urun basePrice'indan nasil turetildigini belirler.
// specialPrice (mutlak fiyat) kaldirildi: fiyat artik anlik hesaplaniyor, boylece
// basePrice degisince kampanyayi ayrica guncelleme derdi kalmiyor.
// Tip, discountValue alaninin nasil yorumlanacagini da tanimlar (asagida).
public enum CampaignType {
    PERCENTAGE_DISCOUNT, // discountValue = indirim yuzdesi (0-100); fiyat = base * (1 - value/100)
    FIXED_DISCOUNT,      // discountValue = base'den dusulen sabit tutar; fiyat = base - value
    FIXED_PRICE          // discountValue = dogrudan satis fiyati; base'den bagimsiz (donmus senaryo)
}
