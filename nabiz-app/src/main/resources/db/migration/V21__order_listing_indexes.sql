-- F3: musteri siparis gecmisi yeni->eski okunur, kalemler siparis/ic-id sirali gelir.
-- PostgreSQL foreign key'ler otomatik index olusturmadigi icin iki erisim yolu aciktir.
CREATE INDEX order_customer_history_idx
    ON "order" (user_id, created_at DESC, id DESC);

CREATE INDEX order_item_order_id_id_idx
    ON order_item (order_id, id);
