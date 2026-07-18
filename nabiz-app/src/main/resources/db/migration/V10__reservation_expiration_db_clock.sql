-- Runtime olusturma zamani icin tek otorite PostgreSQL'dir. Hibernate DB
-- generation kullanir; DEFAULT ise JPA disindaki insert yollarini da korur.
ALTER TABLE basket ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE basket_item ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE "order" ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE report ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

-- ShedLock JDBC provider usingDbTime() ile bu tabloyu PostgreSQL saatiyle yonetir.
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_by  VARCHAR(255) NOT NULL
);

CREATE OR REPLACE PROCEDURE expire_idle_basket_items(
    IN p_timeout_seconds INTEGER,
    IN p_batch_size INTEGER,
    OUT p_expired_count INTEGER
)
LANGUAGE plpgsql
AS $$
BEGIN
    IF p_timeout_seconds IS NULL OR p_timeout_seconds <= 0 THEN
        RAISE EXCEPTION 'p_timeout_seconds must be positive'
            USING ERRCODE = '22023';
    END IF;

    IF p_batch_size IS NULL OR p_batch_size <= 0 THEN
        RAISE EXCEPTION 'p_batch_size must be positive'
            USING ERRCODE = '22023';
    END IF;

    WITH candidates AS (
        SELECT basket_item.id
        FROM basket_item
        WHERE basket_item.status = 'ACTIVE'
          AND basket_item.created_at <=
              CURRENT_TIMESTAMP - make_interval(secs => p_timeout_seconds)
        ORDER BY basket_item.created_at, basket_item.id
        LIMIT p_batch_size
        FOR UPDATE SKIP LOCKED
    ), expired AS (
        UPDATE basket_item
        SET status = 'EXPIRED'
        FROM candidates
        WHERE basket_item.id = candidates.id
          AND basket_item.status = 'ACTIVE'
        RETURNING basket_item.campaign_id, basket_item.quantity
    ), restored_stock AS (
        UPDATE stock
        SET remaining = stock.remaining + expired_by_campaign.quantity
        FROM (
            SELECT campaign_id, SUM(quantity)::INTEGER AS quantity
            FROM expired
            GROUP BY campaign_id
        ) expired_by_campaign
        WHERE stock.campaign_id = expired_by_campaign.campaign_id
        RETURNING stock.campaign_id
    )
    SELECT COUNT(*)::INTEGER
    INTO p_expired_count
    FROM expired;
END;
$$;
