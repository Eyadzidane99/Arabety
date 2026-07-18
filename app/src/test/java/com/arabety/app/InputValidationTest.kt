package com.arabety.app

import com.arabety.app.data.InputValidation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidationTest {
    @Test fun egyptianPhoneRequiresInternationalFormat() {
        assertTrue(InputValidation.isEgyptianPhone("+201012345678"))
        assertFalse(InputValidation.isEgyptianPhone("01012345678"))
        assertFalse(InputValidation.isEgyptianPhone("+20101234567"))
    }

    @Test fun otpMustContainSixDigits() {
        assertTrue(InputValidation.isOtp("123456"))
        assertFalse(InputValidation.isOtp("12345"))
        assertFalse(InputValidation.isOtp("12345a"))
    }

    @Test fun ratingIsBounded() {
        assertTrue(InputValidation.isRating(1))
        assertTrue(InputValidation.isRating(5))
        assertFalse(InputValidation.isRating(0))
        assertFalse(InputValidation.isRating(6))
    }
}

