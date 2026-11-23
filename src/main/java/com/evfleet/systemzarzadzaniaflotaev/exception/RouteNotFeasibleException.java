package com.evfleet.systemzarzadzaniaflotaev.exception;

public class RouteNotFeasibleException extends RuntimeException {

    // Tworzy wyjątek z komunikatem
    public RouteNotFeasibleException(String message) {
        super(message);
    }
}
