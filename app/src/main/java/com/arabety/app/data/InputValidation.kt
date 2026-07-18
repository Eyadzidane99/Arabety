package com.arabety.app.data

object InputValidation {
    fun isEgyptianPhone(value: String): Boolean = value.matches(Regex("^\\+20[0-9]{10}$"))
    fun isOtp(value: String): Boolean = value.matches(Regex("^[0-9]{6}$"))
    fun isRating(value: Int): Boolean = value in 1..5
}

