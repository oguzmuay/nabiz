DROP INDEX idx_basket_item_active_created;

CREATE INDEX idx_basket_item_active_created_id
    ON basket_item (created_at, id)
    WHERE status = 'ACTIVE';
