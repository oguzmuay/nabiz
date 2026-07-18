-- Product.category artik ProductCategory enum'u olarak saklanir. Onceki demo
-- initializer'i Turkce etiketler, performans seed'i ise Turkce sabitler yaziyordu;
-- mevcut veriyi yeni, dilden bagimsiz enum anahtarlarina tasiyoruz.
UPDATE product
SET category = CASE category
    WHEN 'Kahve'          THEN 'COFFEE'
    WHEN 'Aksesuar'       THEN 'ACCESSORY'
    WHEN 'Elektronik'     THEN 'ELECTRONICS'
    WHEN 'ELEKTRONIK'     THEN 'ELECTRONICS'
    WHEN 'Ofis'           THEN 'OFFICE'
    WHEN 'Giyim'          THEN 'CLOTHING'
    WHEN 'MODA'           THEN 'FASHION'
    WHEN 'Spor'           THEN 'SPORTS'
    WHEN 'SPOR'           THEN 'SPORTS'
    WHEN 'Gıda'           THEN 'FOOD'
    WHEN 'Mutfak'         THEN 'KITCHEN'
    WHEN 'Ev'             THEN 'HOME'
    WHEN 'EV'             THEN 'HOME'
    WHEN 'Kırtasiye'      THEN 'STATIONERY'
    WHEN 'Oyuncak'        THEN 'TOYS'
    WHEN 'Kişisel Bakım'  THEN 'PERSONAL_CARE'
    WHEN 'KOZMETIK'       THEN 'COSMETICS'
    ELSE 'OTHER'
END
WHERE category IS NOT NULL;
