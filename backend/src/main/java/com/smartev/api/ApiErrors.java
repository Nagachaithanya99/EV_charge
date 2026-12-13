package com.smartev.api;

import exception.IncompatibleConnectorException;
import exception.InvalidTimeRangeException;
import exception.SlotAlreadyBookedException;
import exception.StationMaintenanceException;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletResponse;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ResponseStatusException.class) public Map<String,String> status(ResponseStatusException e,HttpServletResponse response){response.setStatus(e.getStatusCode().value());return Map.of("message",e.getReason()==null?"Request failed.":e.getReason());}
    @ExceptionHandler({InvalidTimeRangeException.class,SlotAlreadyBookedException.class,StationMaintenanceException.class,IncompatibleConnectorException.class}) public Map<String,String> booking(Exception e,HttpServletResponse response){response.setStatus(e instanceof SlotAlreadyBookedException?409:400);return Map.of("message",e.getMessage());}
    @ExceptionHandler(DataIntegrityViolationException.class) public Map<String,String> conflict(DataIntegrityViolationException e,HttpServletResponse response){response.setStatus(HttpStatus.CONFLICT.value());return Map.of("message","The operation conflicts with existing station, port, or booking data.");}
}
