package com.caffeine.nabiz.model;

public enum ProductCategory {
    COFFEE("Kahve", "Coffee"),
    ACCESSORY("Aksesuar", "Accessory"),
    ELECTRONICS("Elektronik", "Electronics"),
    OFFICE("Ofis", "Office"),
    CLOTHING("Giyim", "Clothing"),
    FASHION("Moda", "Fashion"),
    SPORTS("Spor", "Sports"),
    FOOD("Gıda", "Food"),
    KITCHEN("Mutfak", "Kitchen"),
    HOME("Ev", "Home"),
    STATIONERY("Kırtasiye", "Stationery"),
    TOYS("Oyuncak", "Toys"),
    PERSONAL_CARE("Kişisel Bakım", "Personal Care"),
    COSMETICS("Kozmetik", "Cosmetics"),
    OTHER("Diğer", "Other");

    private final String tr;
    private final String en;

    ProductCategory(String tr, String en) {
        this.tr = tr;
        this.en = en;
    }

    public String getTr() {
        return tr;
    }

    public String getEn() {
        return en;
    }
}
