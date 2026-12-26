package com.safepathjdbc.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputValidatorsTest {

    @Test
    void emailValidation() {
        assertTrue(InputValidators.isValidEmail("user@example.com"));
        assertFalse(InputValidators.isValidEmail("not-an-email"));
        assertFalse(InputValidators.isValidEmail(null));
    }

    @Test
    void latLonBounds() {
        assertTrue(InputValidators.isValidLatitude(47.6));
        assertFalse(InputValidators.isValidLatitude(100));
        assertTrue(InputValidators.isValidLongitude(-122.3));
        assertFalse(InputValidators.isValidLongitude(-200));
    }

    @Test
    void boundingBox() {
        assertTrue(InputValidators.isValidBoundingBox(-122.4, 47.5, -122.2, 47.7));
        assertFalse(InputValidators.isValidBoundingBox(-122.2, 47.5, -122.4, 47.7));
    }

    @Test
    void requireNonBlank() {
        assertThrows(IllegalArgumentException.class, () -> InputValidators.requireNonBlank("  ", "name"));
    }
}
