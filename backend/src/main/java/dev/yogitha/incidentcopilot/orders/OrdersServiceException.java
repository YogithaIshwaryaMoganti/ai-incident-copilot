package dev.yogitha.incidentcopilot.orders;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
public class OrdersServiceException extends RuntimeException {
    public OrdersServiceException(String message) {
        super(message);
    }
}
