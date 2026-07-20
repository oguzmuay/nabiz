package com.caffeine.nabiz.model.dto.campaign;

import com.caffeine.nabiz.model.CampaignType;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateCampaignRequest {

    @NotNull
    private Long productId;

    @NotBlank
    private String name;

    @NotBlank
    private String description;

    @NotNull
    private CampaignType type;

    @NotNull
    @DecimalMin("0")
    private BigDecimal discountValue;

    @NotNull
    private Instant startsAt;

    @NotNull
    private Instant endsAt;

    @Min(0)
    private int initialStock;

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

}
