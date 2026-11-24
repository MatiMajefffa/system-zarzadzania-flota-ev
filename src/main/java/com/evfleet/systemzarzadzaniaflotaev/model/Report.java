package com.evfleet.systemzarzadzaniaflotaev.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Zgłoszenie kierowcy albo powiadomienie dla menedżera. */
@Entity
@Table(name = "reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Report {

    /** Typ: alarm SOS. */
    public static final String TYPE_SOS = "SOS";
    /** Typ: usterka. */
    public static final String TYPE_ISSUE = "USTERKA";
    /** Typ: zmiana statusu trasy. */
    public static final String TYPE_ROUTE_STATUS = "STATUS_TRASY";
    /** Powiadomienia o ładowarkach w bazie. */
    public static final String TYPE_BASE_CHARGING = "LADOWARKA_W_BAZIE";

    /** ID zgłoszenia. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Treść zgłoszenia. */
    @Column(nullable = false, length = 1000)
    private String description;

    /** Typ zgłoszenia. */
    private String type;

    /** Numer rejestracyjny pojazdu. */
    private String vehicleRegistration;

    /** ID zgłaszającego. */
    private String employeeId;

    /** Data zgłoszenia. */
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    /** Status zgłoszenia. */
    @Builder.Default
    private String status = "NOWY";

    /** Ustawia datę i status przed zapisem. */
    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null || this.status.trim().isEmpty() || this.status.equals("NOWY")) {
            this.status = "NIEODCZYTANY";
        }
    }
}