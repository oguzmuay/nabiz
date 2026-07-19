-- Tek admin çalışma alanında bir taslak tutulur. Bu kısıt, iki pod'un aynı anda
-- taslak oluşturduğu yarışta uygulama seviyesindeki önce-oku kontrolünün altındaki
-- doğruluk garantisidir.
CREATE UNIQUE INDEX pricing_rule_set_single_draft_idx
    ON pricing_rule_set ((1))
    WHERE status = 'DRAFT';

-- Faz içi yeniden sıralamada iki sıra değeri transaction boyunca kısa süreli
-- çakışabilir. Kısıt final transaction durumunda yine benzersizliği doğrular.
ALTER TABLE pricing_rule_definition
    DROP CONSTRAINT pricing_rule_definition_order_key;

ALTER TABLE pricing_rule_definition
    ADD CONSTRAINT pricing_rule_definition_order_key
    UNIQUE (rule_set_id, phase, sort_order)
    DEFERRABLE INITIALLY DEFERRED;
