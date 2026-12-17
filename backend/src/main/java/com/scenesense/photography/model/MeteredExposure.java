package com.scenesense.photography.model;

/** The user's camera meter reading, as nominal settings, and its exposure value. */
public record MeteredExposure(String aperture, String shutter, String iso, double ev100) {}
