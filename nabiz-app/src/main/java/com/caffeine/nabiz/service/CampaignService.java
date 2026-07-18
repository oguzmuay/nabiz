package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.Campaign;
import com.caffeine.nabiz.model.Product;
import com.caffeine.nabiz.model.Stock;
import com.caffeine.nabiz.model.dto.CampaignDto;
import com.caffeine.nabiz.model.dto.CampaignRow;
import com.caffeine.nabiz.model.dto.request.CreateCampaignRequest;
import com.caffeine.nabiz.model.dto.request.UpdateCampaignRequest;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.repository.StockRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CampaignService {

    private final ProductRepository productRepository;
    private final CampaignRepository campaignRepository;
    private final StockRepository stockRepository;

    public CampaignService(ProductRepository productRepository,
                           CampaignRepository campaignRepository,
                           StockRepository stockRepository) {
        this.productRepository = productRepository;
        this.campaignRepository = campaignRepository;
        this.stockRepository = stockRepository;
    }

    @Transactional
    public CampaignDto create(CreateCampaignRequest createCampaignRequest) {
        Product product = productRepository.findById(createCampaignRequest.getProductId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Ürün bulunamadı: " + createCampaignRequest.getProductId()));

        Campaign campaign = new Campaign();
        campaign.setProduct(product);
        campaign.setName(createCampaignRequest.getName().trim());
        campaign.setDescription(createCampaignRequest.getDescription().trim());
        campaign.setType(createCampaignRequest.getType());
        campaign.setDiscountValue(createCampaignRequest.getDiscountValue());
        campaign.setStartsAt(createCampaignRequest.getStartsAt());
        campaign.setEndsAt(createCampaignRequest.getEndsAt());
        Campaign savedCampaign = campaignRepository.save(campaign);

        Stock stock = new Stock();
        stock.setCampaign(savedCampaign);
        stock.setRemaining(createCampaignRequest.getInitialStock());
        stockRepository.save(stock);

        return new CampaignDto(
                savedCampaign.getId(),
                savedCampaign.getProduct().getName(),
                stock.getRemaining(),
                savedCampaign.getName(),
                savedCampaign.getDescription(),
                savedCampaign.getType(),
                savedCampaign.getDiscountValue(),
                savedCampaign.getProduct().getBasePrice(),
                savedCampaign.getStartsAt(),
                savedCampaign.getEndsAt());
    }

    @Transactional
    public CampaignDto update(Long id, UpdateCampaignRequest updateCampaignRequest) {
        Campaign campaign = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Kampanya bulunamadı: " + id));

        if (updateCampaignRequest.getName() != null) {
            campaign.setName(updateCampaignRequest.getName().trim());
        }
        if (updateCampaignRequest.getDescription() != null) {
            campaign.setDescription(updateCampaignRequest.getDescription().trim());
        }
        if (updateCampaignRequest.getType() != null) {
            campaign.setType(updateCampaignRequest.getType());
        }
        if (updateCampaignRequest.getDiscountValue() != null) {
            campaign.setDiscountValue(updateCampaignRequest.getDiscountValue());
        }
        if (updateCampaignRequest.getStartsAt() != null) {
            campaign.setStartsAt(updateCampaignRequest.getStartsAt());
        }
        if (updateCampaignRequest.getEndsAt() != null) {
            campaign.setEndsAt(updateCampaignRequest.getEndsAt());
        }

        Stock stock = stockRepository.findByCampaignId(id)
                .orElseThrow(() -> new EntityNotFoundException("Kampanya stoğu bulunamadı: " + id));
        if (updateCampaignRequest.getInitialStock() != null) {
            stock.setRemaining(updateCampaignRequest.getInitialStock());
            stockRepository.save(stock);
        }

        Campaign savedCampaign = campaignRepository.save(campaign);
        return new CampaignDto(
                savedCampaign.getId(),
                savedCampaign.getProduct().getName(),
                stock.getRemaining(),
                savedCampaign.getName(),
                savedCampaign.getDescription(),
                savedCampaign.getType(),
                savedCampaign.getDiscountValue(),
                savedCampaign.getProduct().getBasePrice(),
                savedCampaign.getStartsAt(),
                savedCampaign.getEndsAt());
    }

    @Transactional(readOnly = true)
    public CampaignDto get(Long id) {
        Campaign campaign = campaignRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Kampanya bulunamadı: " + id));
        Stock stock = stockRepository.findByCampaignId(id)
                .orElseThrow(() -> new EntityNotFoundException("Kampanya stoğu bulunamadı: " + id));

        return new CampaignDto(
                campaign.getId(),
                campaign.getProduct().getName(),
                stock.getRemaining(),
                campaign.getName(),
                campaign.getDescription(),
                campaign.getType(),
                campaign.getDiscountValue(),
                campaign.getProduct().getBasePrice(),
                campaign.getStartsAt(),
                campaign.getEndsAt());
    }

    @Transactional(readOnly = true)
    public List<CampaignDto> list() {
        return campaignRepository.findAllForDisplay();
    }
}
