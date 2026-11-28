// backend/src/main/java/com/school/asset/SchoolAssetManagerApplication.java
package com.school.asset;

import com.school.asset.util.AppConstants;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SchoolAssetManagerApplication {

    public static void main(String[] args) {
        // All business dates/times are interpreted in Vietnam local time.
        TimeZone.setDefault(TimeZone.getTimeZone(AppConstants.ZONE));
        SpringApplication.run(SchoolAssetManagerApplication.class, args);
    }
}
