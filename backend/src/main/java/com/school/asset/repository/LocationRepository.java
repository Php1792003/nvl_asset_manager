// backend/src/main/java/com/school/asset/repository/LocationRepository.java
package com.school.asset.repository;

import com.school.asset.entity.Location;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LocationRepository extends JpaRepository<Location, Long> {

    Optional<Location> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    List<Location> findAllByOrderByNameAsc();

    List<Location> findAllByOrderByBuildingAscFloorAscNameAsc();
}
