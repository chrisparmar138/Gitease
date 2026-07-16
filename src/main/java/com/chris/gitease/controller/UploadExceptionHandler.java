package com.chris.gitease.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ControllerAdvice
public class UploadExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> handleMaxSizeException(MaxUploadSizeExceededException exc) {
        String causeMsg = exc.getCause() != null ? exc.getCause().getMessage() : "No inner cause available";
        Throwable rootCause = exc.getRootCause();
        String rootCauseMsg = rootCause != null ? rootCause.getMessage() : "No root cause available";
        
        String message = "Upload rejected by the server!\nException: " + exc.getMessage() + "\nCause: " + causeMsg + "\nRoot Cause: " + rootCauseMsg;
        System.err.println(">>> UPLOAD ERROR DETAILS: " + message);
        
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(message);
    }
}
