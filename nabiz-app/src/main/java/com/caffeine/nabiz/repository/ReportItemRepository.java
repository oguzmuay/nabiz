package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.ReportItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ReportItemRepository extends JpaRepository<ReportItem, Long> {

    List<ReportItem> findAllByReportIdOrderByProductNameAsc(Long reportId);

    @Query("SELECT item.productId FROM ReportItem item WHERE item.report.id = :reportId")
    Set<Long> findCompletedProductIds(@Param("reportId") long reportId);

    @Modifying
    @Query(value = """
            INSERT INTO report_item (
                report_id, product_id, product_code, product_name, status,
                sold_quantity, gross_revenue, total_cost, margin, error_code, error_message
            )
            SELECT :reportId, :productId, :productCode, :productName, :status,
                   :soldQuantity, :grossRevenue, :totalCost, :margin, :errorCode, :errorMessage
            WHERE EXISTS (
                SELECT 1 FROM report
                WHERE id = :reportId AND status = 'RUNNING' AND run_token = :runToken
            )
            ON CONFLICT (report_id, product_id) DO NOTHING
            """, nativeQuery = true)
    int insertResultIfOwned(
            @Param("reportId") long reportId,
            @Param("productId") long productId,
            @Param("productCode") String productCode,
            @Param("productName") String productName,
            @Param("status") String status,
            @Param("soldQuantity") long soldQuantity,
            @Param("grossRevenue") BigDecimal grossRevenue,
            @Param("totalCost") BigDecimal totalCost,
            @Param("margin") BigDecimal margin,
            @Param("errorCode") String errorCode,
            @Param("errorMessage") String errorMessage,
            @Param("runToken") UUID runToken);
}
