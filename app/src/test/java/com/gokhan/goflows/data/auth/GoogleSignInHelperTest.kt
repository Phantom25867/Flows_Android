package com.gokhan.goflows.data.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInHelperTest {

    @Test
    fun `gerçek kullanıcı iptali sessiz kalır`() {
        assertTrue(GoogleSignInHelper.isUserCancel(null))
        assertTrue(GoogleSignInHelper.isUserCancel("activity is cancelled by the user."))
        assertTrue(GoogleSignInHelper.isUserCancel("During begin sign in, failure response from one tap: 16: Cancelled by user."))
    }

    @Test
    fun `imza anahtarı ve yapılandırma hataları iptal sayılmaz`() {
        assertFalse(GoogleSignInHelper.isUserCancel("[16] Account reauth failed."))
        assertFalse(GoogleSignInHelper.isUserCancel("[28444] Developer console is not set up correctly."))
        assertFalse(GoogleSignInHelper.isUserCancel("[10] Developer error"))
    }
}
