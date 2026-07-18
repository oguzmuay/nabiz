package com.caffeine.nabiz.exception;

// reserve sirasinda kampanya zaman penceresi disindaysa (now, startsAt'ten once ya
// da endsAt'ten sonra). Eszamanlilik-kritik degil; okuma-kontrolle yeterli bir is
// kurali (stok yarisindan ayri - bkz. BasketService.reserve).
public class CampaignNotActiveException extends RuntimeException {

    public CampaignNotActiveException(Long campaignId) {
        super("Kampanya aktif degil (zaman penceresi disinda): " + campaignId);
    }
}
