// backend/src/main/java/com/school/asset/entity/Location.java
package com.school.asset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "locations")
public class Location extends BaseEntity {

    @Column(name = "name", nullable = false, unique = true, length = 150)
    private String name;

    @Column(name = "building", length = 50)
    private String building;

    @Column(name = "floor")
    private Integer floor;

    @Column(name = "description", length = 500)
    private String description;

    /** Display name such as "Phòng Tin học 1 (Nhà B - Tầng 2)". */
    public String getDisplayName() {
        StringBuilder sb = new StringBuilder(name);
        if (building != null || floor != null) {
            sb.append(" (");
            if (building != null) {
                sb.append(building);
            }
            if (floor != null) {
                if (building != null) {
                    sb.append(" - ");
                }
                sb.append("Tầng ").append(floor);
            }
            sb.append(")");
        }
        return sb.toString();
    }
}
