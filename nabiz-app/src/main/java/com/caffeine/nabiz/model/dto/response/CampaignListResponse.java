package com.caffeine.nabiz.model.dto.response;

import com.caffeine.nabiz.model.dto.CampaignDto;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class CampaignListResponse {

    private List<CampaignDto> campaigns;

}
