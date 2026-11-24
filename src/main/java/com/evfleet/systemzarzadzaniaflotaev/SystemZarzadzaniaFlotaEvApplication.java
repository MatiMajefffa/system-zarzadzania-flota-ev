package com.evfleet.systemzarzadzaniaflotaev;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Klasa startowa aplikacji Spring Boot. */
@SpringBootApplication
@EnableScheduling
public class SystemZarzadzaniaFlotaEvApplication {

    /**
     * Uruchamia aplikację.
     *
     * @param args argumenty wiersza poleceń
     */
    public static void main(String[] args) {
        SpringApplication.run(SystemZarzadzaniaFlotaEvApplication.class, args);
    }

}
