package com.evfleet.systemzarzadzaniaflotaev.controller;

import com.evfleet.systemzarzadzaniaflotaev.config.SecurityConfig;
import com.evfleet.systemzarzadzaniaflotaev.dto.AuthResponse;
import com.evfleet.systemzarzadzaniaflotaev.dto.VehicleDto;
import com.evfleet.systemzarzadzaniaflotaev.exception.GlobalExceptionHandler;
import com.evfleet.systemzarzadzaniaflotaev.model.Role;
import com.evfleet.systemzarzadzaniaflotaev.model.User;
import com.evfleet.systemzarzadzaniaflotaev.repository.ReportRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.RouteEntityRepository;
import com.evfleet.systemzarzadzaniaflotaev.repository.UserRepository;
import com.evfleet.systemzarzadzaniaflotaev.security.AuthenticationService;
import com.evfleet.systemzarzadzaniaflotaev.security.JwtAuthenticationFilter;
import com.evfleet.systemzarzadzaniaflotaev.security.JwtService;
import com.evfleet.systemzarzadzaniaflotaev.service.FleetSimulationService;
import com.evfleet.systemzarzadzaniaflotaev.service.SimulationClockService;
import com.evfleet.systemzarzadzaniaflotaev.service.StatisticsService;
import com.evfleet.systemzarzadzaniaflotaev.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testy integracyjne warstwy REST: uwierzytelnianie JWT, uprawnienia ról i walidacja danych.
 * Używa prawdziwej konfiguracji Spring Security i prawdziwych tokenów; serwisy i baza są atrapami.
 */
@WebMvcTest(controllers = {VehicleController.class, StatisticsController.class, SimulationController.class,
        UserController.class, ReportController.class, AuthenticationController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, GlobalExceptionHandler.class,
        ApiSecurityTest.FilterConfig.class})
@DisplayName("API – bezpieczeństwo i walidacja")
class ApiSecurityTest {

    /** Konfiguracja testu: filtr JWT działa tylko wewnątrz łańcucha Spring Security. */
    @TestConfiguration
    static class FilterConfig {

        /**
         * Wyłącza osobną rejestrację filtra JWT jako filtra serwletów.
         *
         * @param filter filtr JWT
         * @return wyłączona rejestracja
         */
        @Bean
        FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
            FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
            registration.setEnabled(false);
            return registration;
        }
    }

    /** Klient HTTP testów. */
    @Autowired
    private MockMvc mvc;
    /** Serwis tokenów (prawdziwy). */
    @Autowired
    private JwtService jwtService;

    /** Atrapa wczytywania użytkowników. */
    @MockitoBean
    private UserDetailsService userDetailsService;
    /** Atrapa dostawcy uwierzytelniania. */
    @MockitoBean
    private AuthenticationProvider authenticationProvider;
    /** Atrapa serwisu pojazdów. */
    @MockitoBean
    private VehicleService vehicleService;
    /** Atrapa serwisu statystyk. */
    @MockitoBean
    private StatisticsService statisticsService;
    /** Atrapa zegara symulacji. */
    @MockitoBean
    private SimulationClockService clockService;
    /** Atrapa symulacji floty. */
    @MockitoBean
    private FleetSimulationService fleetSimulationService;
    /** Atrapa repozytorium użytkowników. */
    @MockitoBean
    private UserRepository userRepository;
    /** Atrapa repozytorium zgłoszeń. */
    @MockitoBean
    private ReportRepository reportRepository;
    /** Atrapa repozytorium tras. */
    @MockitoBean
    private RouteEntityRepository routeRepository;
    /** Atrapa serwisu logowania. */
    @MockitoBean
    private AuthenticationService authenticationService;

    /** Administrator testowy. */
    private final User admin = user(1L, Role.ADMIN);
    /** Menedżer testowy. */
    private final User manager = user(1001L, Role.MANAGER);
    /** Kierowca testowy. */
    private final User driver = user(1006L, Role.DRIVER);

    /**
     * Tworzy użytkownika testowego.
     *
     * @param id identyfikator (login)
     * @param role rola
     * @return użytkownik
     */
    private static User user(Long id, Role role) {
        return User.builder().id(id).firstName("Test").lastName(role.name()).email(id + "@test.pl")
                .password("x").role(role).build();
    }

    /** Ustawia atrapę wczytywania użytkowników po loginie. */
    @BeforeEach
    void setUp() {
        when(userDetailsService.loadUserByUsername(anyString())).thenAnswer(invocation -> {
            String login = invocation.getArgument(0);
            return List.of(admin, manager, driver).stream()
                    .filter(user -> user.getUsername().equals(login))
                    .findFirst()
                    .orElseThrow(() -> new UsernameNotFoundException(login));
        });
    }

    /**
     * Wysyła zapytanie z tokenem użytkownika.
     *
     * @param request zapytanie
     * @param user zalogowany użytkownik
     * @return wynik zapytania
     * @throws Exception błąd wykonania
     */
    private ResultActions as(MockHttpServletRequestBuilder request, User user) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + jwtService.generateToken(user)));
    }

    /**
     * Zwraca poprawny pojazd w formacie JSON z podmienionym fragmentem.
     *
     * @param field nazwa pola do podmiany albo null
     * @param value nowa wartość JSON
     * @return treść zapytania
     */
    private static String vehicleJson(String field, String value) {
        String json = """
                {"registrationNumber":"SK 12345","model":"Kia EV6","batteryCapacityKWh":77.4,
                 "stateOfCharge":85,"status":"DOSTEPNY","vehicleType":"OSOBOWY",
                 "currentBase":"Baza Katowice","totalMileage":0}
                """;
        if (field == null) {
            return json;
        }
        return json.replaceAll("\"" + field + "\":[^,}]+", "\"" + field + "\":" + value);
    }

    /** Testy uwierzytelniania tokenem JWT. */
    @Nested
    @DisplayName("Uwierzytelnianie")
    class Authentication {

        /** Sprawdza odmowę bez tokenu. */
        @Test
        @DisplayName("T-API-01: zapytanie bez tokenu → 403")
        void noTokenIsRejected() throws Exception {
            mvc.perform(get("/api/vehicles")).andExpect(status().isForbidden());
        }

        /** Sprawdza odmowę z losowym tekstem zamiast tokenu. */
        @Test
        @DisplayName("T-API-02: niepoprawny token → 403")
        void invalidTokenIsRejected() throws Exception {
            mvc.perform(get("/api/vehicles").header("Authorization", "Bearer abc.def.ghi"))
                    .andExpect(status().isForbidden());
        }

        /** Sprawdza odmowę z przeterminowanym tokenem. */
        @Test
        @DisplayName("T-API-03: przeterminowany token → 403")
        void expiredTokenIsRejected() throws Exception {
            JwtService expiredTokens = new JwtService();
            ReflectionTestUtils.setField(expiredTokens, "secretKey", ReflectionTestUtils.getField(jwtService, "secretKey"));
            ReflectionTestUtils.setField(expiredTokens, "jwtExpiration", -1000L);
            mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + expiredTokens.generateToken(manager)))
                    .andExpect(status().isForbidden());
        }

        /** Sprawdza odmowę dla tokenu usuniętego użytkownika. */
        @Test
        @DisplayName("T-API-04: token użytkownika, którego nie ma w bazie → 403")
        void tokenOfUnknownUserIsRejected() throws Exception {
            as(get("/api/vehicles"), user(9999L, Role.MANAGER)).andExpect(status().isForbidden());
        }

        /** Sprawdza dostęp z poprawnym tokenem. */
        @Test
        @DisplayName("T-API-05: poprawny token → 200")
        void validTokenIsAccepted() throws Exception {
            when(vehicleService.getAllVehicles()).thenReturn(List.of());
            as(get("/api/vehicles"), driver).andExpect(status().isOk());
        }

        /** Sprawdza, że logowanie jest dostępne bez tokenu. */
        @Test
        @DisplayName("T-API-06: logowanie (/api/auth/login) dostępne bez tokenu")
        void loginIsPublic() throws Exception {
            when(authenticationService.authenticate(any())).thenReturn(new AuthResponse("token", 1006L));
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"employeeId\":1006,\"password\":\"0000\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeId").value(1006));
        }
    }

    /** Testy uprawnień ról do endpointów. */
    @Nested
    @DisplayName("Uprawnienia ról")
    class Authorization {

        /** Sprawdza, że kierowca nie doda pojazdu. */
        @Test
        @DisplayName("T-API-07: kierowca – dodanie pojazdu → 403")
        void driverCannotAddVehicle() throws Exception {
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson(null, null)), driver)
                    .andExpect(status().isForbidden());
            verify(vehicleService, never()).saveVehicle(any());
        }

        /** Sprawdza, że kierowca nie zobaczy statystyk firmy. */
        @Test
        @DisplayName("T-API-08: kierowca – statystyki firmy → 403")
        void driverCannotSeeStatistics() throws Exception {
            as(get("/api/statistics"), driver).andExpect(status().isForbidden());
        }

        /** Sprawdza, że kierowca nie zobaczy listy kierowców. */
        @Test
        @DisplayName("T-API-09: kierowca – lista kierowców → 403")
        void driverCannotListDrivers() throws Exception {
            as(get("/api/users/drivers"), driver).andExpect(status().isForbidden());
        }

        /** Sprawdza, że kierowca nie zobaczy zgłoszeń wszystkich kierowców. */
        @Test
        @DisplayName("T-API-10: kierowca – wszystkie zgłoszenia → 403")
        void driverCannotSeeAllReports() throws Exception {
            as(get("/api/reports"), driver).andExpect(status().isForbidden());
        }

        /** Sprawdza, że kierowca nie zmieni przyspieszenia symulacji ani jej nie uruchomi. */
        @Test
        @DisplayName("T-API-11: kierowca – zmiana prędkości / uruchomienie symulacji → 403")
        void driverCannotControlSimulation() throws Exception {
            as(put("/api/simulation/speed").contentType(MediaType.APPLICATION_JSON).content("{\"speed\":60}"), driver)
                    .andExpect(status().isForbidden());
            as(post("/api/simulation/fleet").contentType(MediaType.APPLICATION_JSON).content("{\"days\":7}"), driver)
                    .andExpect(status().isForbidden());
            verify(clockService, never()).setSpeed(anyDouble());
            verify(fleetSimulationService, never()).start(anyInt());
        }

        /** Sprawdza, że kierowca może odczytać prędkość symulacji. */
        @Test
        @DisplayName("T-API-12: kierowca – odczyt prędkości symulacji → 200")
        void driverCanReadSpeed() throws Exception {
            when(clockService.getCurrentSpeed()).thenReturn(10.0);
            as(get("/api/simulation/speed"), driver).andExpect(status().isOk()).andExpect(jsonPath("$.speed").value(10.0));
        }

        /** Sprawdza dostęp menedżera do jego funkcji. */
        @Test
        @DisplayName("T-API-13: menedżer – statystyki, kierowcy, zgłoszenia, prędkość symulacji → 200")
        void managerHasAccess() throws Exception {
            when(clockService.setSpeed(60)).thenReturn(60.0);
            as(get("/api/statistics"), manager).andExpect(status().isOk());
            as(get("/api/users/drivers"), manager).andExpect(status().isOk());
            as(get("/api/reports"), manager).andExpect(status().isOk());
            as(put("/api/simulation/speed").contentType(MediaType.APPLICATION_JSON).content("{\"speed\":60}"), manager)
                    .andExpect(status().isOk());
        }

        /** Sprawdza, że administrator dziedziczy uprawnienia menedżera. */
        @Test
        @DisplayName("T-API-14: administrator dziedziczy uprawnienia menedżera (hierarchia ról)")
        void adminInheritsManager() throws Exception {
            as(get("/api/statistics"), admin).andExpect(status().isOk());
        }
    }

    /** Testy walidacji danych wejściowych. */
    @Nested
    @DisplayName("Walidacja danych")
    class Validation {

        /** Sprawdza dodanie poprawnego pojazdu. */
        @Test
        @DisplayName("T-WAL-01: poprawny pojazd → 201 Created")
        void validVehicleIsCreated() throws Exception {
            when(vehicleService.saveVehicle(any())).thenAnswer(invocation -> invocation.<VehicleDto>getArgument(0));
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson(null, null)), manager)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.registrationNumber").value("SK 12345"));
        }

        /** Sprawdza odrzucenie stanu baterii powyżej 100%. */
        @Test
        @DisplayName("T-WAL-02: SoC = 150% → 400 z komunikatem dla pola")
        void socAbove100IsRejected() throws Exception {
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson("stateOfCharge", "150")), manager)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.stateOfCharge").value("Stan naładowania nie może być większy niż 100%"));
            verify(vehicleService, never()).saveVehicle(any());
        }

        /** Sprawdza odrzucenie ujemnej pojemności baterii. */
        @Test
        @DisplayName("T-WAL-03: pojemność baterii ujemna → 400")
        void negativeCapacityIsRejected() throws Exception {
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson("batteryCapacityKWh", "-5")), manager)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.batteryCapacityKWh").value("Pojemność baterii musi być większa od zera"));
        }

        /** Sprawdza odrzucenie pustego numeru rejestracyjnego. */
        @Test
        @DisplayName("T-WAL-04: pusty numer rejestracyjny → 400")
        void blankRegistrationIsRejected() throws Exception {
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson("registrationNumber", "\"  \"")), manager)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.registrationNumber").value("Numer rejestracyjny nie może być pusty"));
        }

        /** Sprawdza odrzucenie ujemnego przebiegu. */
        @Test
        @DisplayName("T-WAL-05: ujemny przebieg → 400")
        void negativeMileageIsRejected() throws Exception {
            as(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleJson("totalMileage", "-1")), manager)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.totalMileage").value("Przebieg nie może być ujemny"));
        }

        /** Sprawdza odrzucenie odwróconego zakresu dat statystyk. */
        @Test
        @DisplayName("T-WAL-06: statystyki – data początkowa po końcowej → 400")
        void reversedStatisticsRangeIsRejected() throws Exception {
            as(get("/api/statistics").param("from", "2026-12-01").param("to", "2026-11-01"), manager)
                    .andExpect(status().isBadRequest());
        }

        /** Sprawdza odrzucenie zbyt długiego okresu statystyk. */
        @Test
        @DisplayName("T-WAL-07: statystyki – okres dłuższy niż 400 dni → 400")
        void tooLongStatisticsRangeIsRejected() throws Exception {
            as(get("/api/statistics").param("from", "2024-01-01").param("to", "2026-01-01"), manager)
                    .andExpect(status().isBadRequest());
        }

        /** Sprawdza odrzucenie symulacji z liczbą dni poza zakresem. */
        @Test
        @DisplayName("T-WAL-08: symulacja floty – 0 lub 201 dni → 400")
        void fleetSimulationDaysOutOfRange() throws Exception {
            as(post("/api/simulation/fleet").contentType(MediaType.APPLICATION_JSON).content("{\"days\":0}"), manager)
                    .andExpect(status().isBadRequest());
            as(post("/api/simulation/fleet").contentType(MediaType.APPLICATION_JSON).content("{\"days\":201}"), manager)
                    .andExpect(status().isBadRequest());
            verify(fleetSimulationService, never()).start(anyInt());
        }

        /** Sprawdza odmowę drugiego uruchomienia trwającej symulacji. */
        @Test
        @DisplayName("T-WAL-09: symulacja floty już trwa → 409 Conflict")
        void fleetSimulationAlreadyRunning() throws Exception {
            when(fleetSimulationService.start(7)).thenReturn(false);
            as(post("/api/simulation/fleet").contentType(MediaType.APPLICATION_JSON).content("{\"days\":7}"), manager)
                    .andExpect(status().isConflict());
        }
    }
}
