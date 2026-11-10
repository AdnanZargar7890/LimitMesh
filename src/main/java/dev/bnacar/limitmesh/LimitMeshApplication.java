package dev.bnacar.limitmesh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LimitMeshApplication {

    public static void main(String[] args) {
        SpringApplication.run(LimitMeshApplication.class, args);
    }

}
