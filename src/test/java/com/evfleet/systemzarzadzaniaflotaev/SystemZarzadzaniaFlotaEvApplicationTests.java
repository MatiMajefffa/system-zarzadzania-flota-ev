package com.evfleet.systemzarzadzaniaflotaev;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@DisplayName("Aplikacja – uruchomienie z bazą PostGIS")
class SystemZarzadzaniaFlotaEvApplicationTests {

    // Sprawdza, czy aplikacja się uruchamia
    @Test
    @DisplayName("T-APP-01: kontekst aplikacji uruchamia się z bazą danych")
    void contextLoads() {
    }

}
