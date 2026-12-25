package com.upialert.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UPIParserTest {

    @Test
    fun parsesPhonePeHasSentToYourBankAccount() {
        val res1 = UPIParser.parseNotification(
            UPIParser.PKG_PHONEPE,
            "Money received",
            "Money received RAJU ALI KHAN has sent ₹20 to your bank account State Bank of India-0614"
        )
        assertNotNull(res1)
        assertEquals("Raju Ali Khan", res1!!.username)
        assertEquals(20.0, res1.amount, 0.01)

        val res2 = UPIParser.parseNotification(
            UPIParser.PKG_PHONEPE,
            "Money received",
            "RAJU ALI KHAN has sent ₹20 to your bank account State Bank of India-0614"
        )
        assertNotNull(res2)
        assertEquals("Raju Ali Khan", res2!!.username)
        assertEquals(20.0, res2.amount, 0.01)
    }

    @Test
    fun parsesPhonePeUnspacedName() {
        val res = UPIParser.parseNotification(
            UPIParser.PKG_PHONEPE,
            "Money received",
            "Money received RAJUALIKHAN has sent ₹500.50 to your bank account State Bank of India-0614"
        )
        assertNotNull(res)
        assertEquals("Raju Ali Khan", res!!.username)
        assertEquals(500.50, res.amount, 0.01)
    }

    @Test
    fun parsesPhonePeClassicReceivedFrom() {
        val res = UPIParser.parseNotification(
            UPIParser.PKG_PHONEPE,
            "PhonePe",
            "₹100 received from RAHUL via UPI"
        )
        assertNotNull(res)
        assertEquals("Rahul", res!!.username)
        assertEquals(100.0, res.amount, 0.01)
    }

    @Test
    fun parsesBhimReceivedInAccount() {
        val res = UPIParser.parseNotification(
            UPIParser.PKG_BHIM,
            "Bharat Interface for Money",
            "Bharat Interface for Money Received INR 100.00 in your State Bank Of India account(XX0614) from RAJU ALI KHAN (**khan@upi). For further details, please check the transaction history on your BHIM app."
        )
        assertNotNull(res)
        assertEquals("Raju Ali Khan", res!!.username)
        assertEquals(100.0, res.amount, 0.01)
    }

    @Test
    fun parsesGooglePayReceivedFrom() {
        val res = UPIParser.parseNotification(
            UPIParser.PKG_GPAY,
            "Google Pay",
            "You received ₹150 from Aman Sharma"
        )
        assertNotNull(res)
        assertEquals("Aman Sharma", res!!.username)
        assertEquals(150.0, res.amount, 0.01)
    }

    @Test
    fun ignoresOutgoingAndPaymentRequests() {
        assertNull(
            UPIParser.parseNotification(
                UPIParser.PKG_PHONEPE,
                "Money sent",
                "Money sent You sent ₹200 to Zomato"
            )
        )
        assertNull(
            UPIParser.parseNotification(
                UPIParser.PKG_PHONEPE,
                "PhonePe",
                "Paid ₹50 to Chai Point"
            )
        )
        assertNull(
            UPIParser.parseNotification(
                UPIParser.PKG_GPAY,
                "Payment request",
                "Payment request Raju requested ₹100"
            )
        )
    }
}
