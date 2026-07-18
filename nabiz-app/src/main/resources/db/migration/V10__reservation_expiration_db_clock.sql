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