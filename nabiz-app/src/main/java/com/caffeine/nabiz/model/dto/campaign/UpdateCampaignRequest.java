package com.caffeine.nabiz.model.dto.campaign;

import com.caffeine.nabiz.model.CampaignType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCampaignRequest {

    @Size(min = 1, max = 255)
    private String name;

    @Size(min = 1, max = 255)
    private String description;
    private CampaignType type;

    @DecimalMin("0")
    private BigDecimal discountValue;
    private Instant startsAt;
    private Instant endsAt;

    @Min(0)
    private Integer initialStock;

    @AssertTrue(message = "Yüzde indirim 100'den büyük olamaz")
    public boolean isPercentageDiscountValid() {
        return type != CampaignType.PERCENTAGE_DISCOUNT
                || discountValue == null
                || discountValue.compareTo(new BigDecimal("100")) <= 0;
    }

    @AssertTrue(message = "Bitiş zamanı başlangıç zamanından sonra olmalıdır")
    public boolean isTimeWindowValid() {
        return startsAt == null || endsAt == null || startsAt.isBefore(endsAt);
    }

    @AssertTrue(message = "Kampanya adı boş olamaz")
    public boolean isNameValid() {
        return name == null || !name.isBlank();
    }

    @AssertTrue(message = "Kampanya açıklaması boş olamaz")
    public boolean isDescriptionValid() {
        return description == null || !description.isBlank();
    }
}
