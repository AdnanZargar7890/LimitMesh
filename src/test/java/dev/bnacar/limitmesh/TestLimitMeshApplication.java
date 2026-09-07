package dev.bnacar.limitmesh;

import org.springframework.boot.SpringApplication;

public class TestLimitMeshApplication {

    public static void main(String[] args) {
        SpringApplication.from(LimitMeshApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
