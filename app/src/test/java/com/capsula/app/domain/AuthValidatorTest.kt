package com.capsula.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidatorTest {

    @Test
    fun `valid sign up has no errors`() {
        val result = AuthValidator.validateSignUp("Anna", "anna@mail.com", "secret1", "secret1")
        assertTrue(result.isValid)
    }

    @Test
    fun `bad email, short password and different confirm are reported`() {
        val result = AuthValidator.validateSignUp("", "anna@mail", "123", "1234")
        assertFalse(result.isValid)
        assertNotNull(result.nameError)
        assertNotNull(result.emailError)
        assertNotNull(result.passwordError)
        assertNotNull(result.confirmError)
    }

    @Test
    fun `email with spaces around is accepted`() {
        assertNull(AuthValidator.emailError("  anna@mail.com "))
        assertEquals("Enter your email", AuthValidator.emailError(" "))
    }

    @Test
    fun `sign in only needs an email and a password`() {
        assertTrue(AuthValidator.validateSignIn("anna@mail.com", "x").isValid)
        assertNotNull(AuthValidator.validateSignIn("anna@mail.com", "").passwordError)
    }
}
