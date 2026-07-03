package com.learninglab.rewards.service;

/**
 * 📖 WHAT THIS IS — thrown when a request is VALID but the business says
 * no ("not enough points", "out of stock"). GlobalExceptionHandler maps it
 * to HTTP 422 Unprocessable Entity — distinct from 400 (malformed input)
 * and 404 (doesn't exist). Getting these codes right is a real interview
 * and code-review topic.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
