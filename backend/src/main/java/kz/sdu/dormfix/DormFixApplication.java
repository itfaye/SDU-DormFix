package kz.sdu.dormfix;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling


@SpringBootApplication
public class DormFixApplication {
    public static void main(String[] args) {
        SpringApplication.run(DormFixApplication.class, args);
    }
}
