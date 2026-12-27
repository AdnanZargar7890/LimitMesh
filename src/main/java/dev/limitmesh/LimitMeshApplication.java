package dev.limitmesh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@SuppressWarnings("PMD.UseUtilityClass") // Spring instantiates this configuration class.
public class LimitMeshApplication {

    public static void main(String[] args) {
        SpringApplication.run(LimitMeshApplication.class, args);
    }

}
