-- Tuketicinin KENDI semasi. nabiz-app'in tablolariyla kesismez: ayri servis,
-- ayri sema, ayri dedup deposu (LIMITATIONS §4).
CREATE SCHEMA IF NOT EXISTS nabiz_consumer;

CREATE TABLE IF NOT EXISTS nabiz_consumer.processed_events (
    -- event_id = yayin tarafindaki outbox PK'si (Karar 8). PRIMARY KEY olmasi
    -- dedup'in kendisi: ikinci INSERT ON CONFLICT ile 0 satir etkiler.
    event_id     TEXT        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
