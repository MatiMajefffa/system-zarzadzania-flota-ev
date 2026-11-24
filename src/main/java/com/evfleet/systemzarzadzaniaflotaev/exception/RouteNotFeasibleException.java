package com.evfleet.systemzarzadzaniaflotaev.exception;

/** Wyjątek, gdy trasy nie da się przejechać danym pojazdem. */
public class RouteNotFeasibleException extends RuntimeException {

    /**
     * Tworzy wyjątek z komunikatem.
     *
     * @param message opis przyczyny
     */
    public RouteNotFeasibleException(String message) {
        super(message);
    }
}
