package dev.limitmesh.controller;

/**
 * Minimal error response for client-facing API failures.
 */
public record ApiErrorResponse(String error) {
}
