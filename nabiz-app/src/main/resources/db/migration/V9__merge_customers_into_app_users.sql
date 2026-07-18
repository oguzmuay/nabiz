-- Customer ve AppUser ayni domain kavramiydi. Profil, kimlik dogrulama ve
-- siparis/sepet sahipligini tek app_user kaydinda birlestirir.

ALTER TABLE app_user ADD COLUMN name VARCHAR(255);
ALTER TABLE app_user ADD COLUMN email VARCHAR(255);

-- Eski customer kimliklerini yeni app_user kimliklerine tasirken kullanilan
-- gecici esleme. Ayni customer'a birden fazla hesap bagliysa en eski hesap
-- domain verisinin sahibi olur; diger hesaplar bagimsiz kullanici olarak korunur.
CREATE TEMPORARY TABLE customer_user_map (
    customer_id BIGINT PRIMARY KEY,
    user_id     BIGINT NOT NULL UNIQUE
) ON COMMIT DROP;

INSERT INTO customer_user_map (customer_id, user_id)
SELECT customer_id, min(id)
FROM app_user
WHERE customer_id IS NOT NULL
GROUP BY customer_id;

UPDATE app_user u
SET name = c.name
FROM customer c
WHERE u.customer_id = c.id;

UPDATE app_user u
SET email = c.email
FROM customer c
JOIN customer_user_map m ON m.customer_id = c.id
WHERE u.id = m.user_id;

-- Auth hesabi olmayan eski customer kayitlari da kaybolmaz. Parolalari
-- bilinmedigi icin bu kullanicilar bilincli olarak disabled olusturulur.
INSERT INTO app_user (username, name, email, password_hash, role, enabled)
SELECT 'migrated-user-' || c.id || '-' || md5(c.email),
       c.name,
       c.email,
       '!MIGRATED_USER_HAS_NO_PASSWORD!',
       'ROLE_USER',
       false
FROM customer c
LEFT JOIN customer_user_map m ON m.customer_id = c.id
WHERE m.customer_id IS NULL;

INSERT INTO customer_user_map (customer_id, user_id)
SELECT c.id, u.id
FROM customer c
JOIN app_user u ON u.email = c.email
LEFT JOIN customer_user_map m ON m.customer_id = c.id
WHERE m.customer_id IS NULL;

-- Customer'a bagli olmayan adminler ve ikincil hesaplar icin profil alanlarini
-- tamamla. .invalid alani gercek e-posta adresleriyle karismamasi icin kullanilir.
UPDATE app_user
SET name = coalesce(name, username),
    email = coalesce(email, 'legacy-app-user-' || id || '@nabiz.invalid');

-- Nadir de olsa eski bir customer e-postasi uretilen placeholder ile ayniysa
-- canonical olmayan hesabi deterministik baska bir adrese tasi.
UPDATE app_user u
SET email = 'legacy-app-user-' || u.id || '-' || md5(u.email) || '@nabiz.invalid'
WHERE NOT EXISTS (SELECT 1 FROM customer_user_map m WHERE m.user_id = u.id)
  AND EXISTS (
      SELECT 1
      FROM app_user other
      WHERE other.id <> u.id AND other.email = u.email
  );

ALTER TABLE customer_metrics DROP CONSTRAINT customer_metrics_customer_id_fkey;
ALTER TABLE customer_assigned_segment DROP CONSTRAINT customer_assigned_segment_customer_id_fkey;
ALTER TABLE customer_segment DROP CONSTRAINT customer_segment_customer_id_fkey;
ALTER TABLE "order" DROP CONSTRAINT order_customer_id_fkey;
ALTER TABLE basket DROP CONSTRAINT basket_customer_id_fkey;
ALTER TABLE app_user DROP CONSTRAINT app_user_customer_id_fkey;

UPDATE customer_metrics cm
SET customer_id = m.user_id
FROM customer_user_map m
WHERE cm.customer_id = m.customer_id;

UPDATE customer_assigned_segment cas
SET customer_id = m.user_id
FROM customer_user_map m
WHERE cas.customer_id = m.customer_id;

UPDATE customer_segment cs
SET customer_id = m.user_id
FROM customer_user_map m
WHERE cs.customer_id = m.customer_id;

UPDATE "order" o
SET customer_id = m.user_id
FROM customer_user_map m
WHERE o.customer_id = m.customer_id;

UPDATE basket b
SET customer_id = m.user_id
FROM customer_user_map m
WHERE b.customer_id = m.customer_id;

ALTER TABLE app_user DROP COLUMN customer_id;

ALTER TABLE customer_metrics RENAME TO user_metrics;
ALTER TABLE user_metrics RENAME COLUMN customer_id TO user_id;
ALTER TABLE customer_assigned_segment RENAME TO user_assigned_segment;
ALTER TABLE user_assigned_segment RENAME COLUMN customer_id TO user_id;
ALTER TABLE customer_segment RENAME TO user_segment;
ALTER TABLE user_segment RENAME COLUMN customer_id TO user_id;
ALTER TABLE "order" RENAME COLUMN customer_id TO user_id;
ALTER TABLE basket RENAME COLUMN customer_id TO user_id;

ALTER TABLE user_metrics
    ADD CONSTRAINT user_metrics_user_id_fkey FOREIGN KEY (user_id) REFERENCES app_user (id);
ALTER TABLE user_assigned_segment
    ADD CONSTRAINT user_assigned_segment_user_id_fkey FOREIGN KEY (user_id) REFERENCES app_user (id);
ALTER TABLE user_segment
    ADD CONSTRAINT user_segment_user_id_fkey FOREIGN KEY (user_id) REFERENCES app_user (id);
ALTER TABLE "order"
    ADD CONSTRAINT order_user_id_fkey FOREIGN KEY (user_id) REFERENCES app_user (id);
ALTER TABLE basket
    ADD CONSTRAINT basket_user_id_fkey FOREIGN KEY (user_id) REFERENCES app_user (id);

ALTER TABLE app_user ALTER COLUMN name SET NOT NULL;
ALTER TABLE app_user ALTER COLUMN email SET NOT NULL;
ALTER TABLE app_user ADD CONSTRAINT app_user_email_key UNIQUE (email);

DROP TABLE customer;
