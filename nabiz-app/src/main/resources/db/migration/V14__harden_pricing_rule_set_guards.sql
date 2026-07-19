-- Uygulanmış V12 değiştirilemez. Draft guard'ın FK cascade ve parent değiştirme
-- köşe durumları yeni migration ile düzeltilir.

CREATE OR REPLACE FUNCTION require_draft_pricing_rule_set()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    old_rule_set_id BIGINT;
    new_rule_set_id BIGINT;
    old_status VARCHAR(255);
    new_status VARCHAR(255);
BEGIN
    IF TG_TABLE_NAME = 'pricing_rule_definition' THEN
        IF TG_OP IN ('UPDATE', 'DELETE') THEN
            old_rule_set_id = OLD.rule_set_id;
        END IF;
        IF TG_OP IN ('INSERT', 'UPDATE') THEN
            new_rule_set_id = NEW.rule_set_id;
        END IF;
    ELSE
        IF TG_OP IN ('UPDATE', 'DELETE') THEN
            SELECT rule_set_id INTO old_rule_set_id
            FROM pricing_rule_definition WHERE id = OLD.rule_definition_id;
        END IF;
        IF TG_OP IN ('INSERT', 'UPDATE') THEN
            SELECT rule_set_id INTO new_rule_set_id
            FROM pricing_rule_definition WHERE id = NEW.rule_definition_id;
        END IF;
    END IF;

    SELECT status INTO old_status FROM pricing_rule_set WHERE id = old_rule_set_id;
    SELECT status INTO new_status FROM pricing_rule_set WHERE id = new_rule_set_id;

    -- Parent DRAFT silinirken FK cascade child satırlarını parent artık görünmezken
    -- silebilir. Doğrudan child silmede parent görünür ve aşağıdaki kontrol çalışır.
    IF TG_OP = 'DELETE' AND old_status IS NULL THEN
        RETURN OLD;
    END IF;
    IF TG_OP IN ('UPDATE', 'DELETE') AND old_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Only DRAFT pricing rule sets can be changed' USING ERRCODE = '55000';
    END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') AND new_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Only DRAFT pricing rule sets can be changed' USING ERRCODE = '55000';
    END IF;

    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;
