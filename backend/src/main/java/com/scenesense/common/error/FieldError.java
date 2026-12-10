package com.scenesense.common.error;

/** One entry of an error response's {@code details} array. */
public record FieldError(String field, String message) {}
