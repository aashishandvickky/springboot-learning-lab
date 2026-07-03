package com.learninglab.rewards.service;

/**
 * 📖 WHAT THIS IS — thrown when an id doesn't exist. Unchecked (extends
 * RuntimeException) so it bubbles up freely; GlobalExceptionHandler in the
 * web layer turns it into an HTTP 404 response. Business code never thinks
 * about HTTP — that separation is the whole layering lesson.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String what, Long id) {
        super(what + " " + id + " not found");
    }
}
