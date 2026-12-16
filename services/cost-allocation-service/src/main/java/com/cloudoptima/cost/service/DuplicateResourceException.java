package com.cloudoptima.cost.service;

/**
 * Thrown when attempting to create a resource with an already existing unique key.
 */
public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) {
        super(message);
    }
}
