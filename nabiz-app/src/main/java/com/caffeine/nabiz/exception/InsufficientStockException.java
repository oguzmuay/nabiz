package com.caffeine.nabiz.exception;

// F1/Karar 6: kosullu atomic stok dusumu 0 satir etkiledi => kova yetmedi.
// reserve bunu firlatir; basarili rezervasyon = exception yok. Bu, F1 testinin
// sozlesme yuzeyi: 100 thread'ten kac tanesi bu exception'i yer, kalan = baslangic stogu.
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(Long campaignId) {
        super("Kampanya kovasinda yeterli stok yok: " + campaignId);
    }
}
