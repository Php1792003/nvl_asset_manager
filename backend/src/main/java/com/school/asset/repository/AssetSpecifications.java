// backend/src/main/java/com/school/asset/repository/AssetSpecifications.java
package com.school.asset.repository;

import com.school.asset.entity.Asset;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.HealthLevel;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic JPA Specifications for filtering and searching non-deleted assets.
 */
public final class AssetSpecifications {

    private AssetSpecifications() {
    }

    public static Specification<Asset> filter(String keyword,
                                              Long categoryId,
                                              Long locationId,
                                              AssetStatus status,
                                              ConditionLevel conditionLevel,
                                              HealthLevel healthLevel) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("deleted")));

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("assetCode")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("model"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("serialNumber"), "")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (locationId != null) {
                predicates.add(cb.equal(root.get("location").get("id"), locationId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (conditionLevel != null) {
                predicates.add(cb.equal(root.get("conditionLevel"), conditionLevel));
            }
            if (healthLevel != null) {
                predicates.add(cb.equal(root.get("healthLevel"), healthLevel));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
