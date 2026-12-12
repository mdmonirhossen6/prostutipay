package com.prostuti.bd.payverify

import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.parser.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class SmsParserTest {

    private fun dhakaMillis(pattern: String, value: String): Long {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        }
        return sdf.parse(value)!!.time
    }

    @Test
    fun parsesRealBkashSampleExactly() {
        val sms = "You have received Tk 139.00 from 01608920854. Fee Tk 0.00. " +
            "Balance Tk 714.05. TrxID DL57F0G03D at 05/12/2026 13:19"

        val parsed = SmsParser.parse("bKash", sms, 1_700_000_000_000L)

        assertNotNull(parsed)
        assertEquals(PaymentProvider.BKASH, parsed!!.provider)
        assertEquals("DL57F0G03D", parsed.trxId)
        assertEquals(139.00, parsed.amountTk, 0.001)
        assertEquals("01608920854", parsed.senderNumber)
        assertEquals(dhakaMillis("dd/MM/yyyy HH:mm", "05/12/2026 13:19"), parsed.smsTimeMillis)
    }

    @Test
    fun parsesRealNagadMultilineSampleExactly() {
        val sms = "Money Received.\n" +
            "Amount: Tk 160.00\n" +
            "Sender: 01572927339\n" +
            "Ref: N/A\n" +
            "TxnID: 76ANLT5M\n" +
            "Balance: Tk 1546.08\n" +
            "10/11/2026 22:21"

        val parsed = SmsParser.parse("NAGAD", sms, 1_700_000_000_000L)

        assertNotNull(parsed)
        assertEquals(PaymentProvider.NAGAD, parsed!!.provider)
        assertEquals("76ANLT5M", parsed.trxId)
        assertEquals(160.00, parsed.amountTk, 0.001)
        assertEquals("01572927339", parsed.senderNumber)
        assertEquals(dhakaMillis("dd/MM/yyyy HH:mm", "10/11/2026 22:21"), parsed.smsTimeMillis)
    }

    @Test
    fun parsesThousandsCommasAndExtraWhitespace() {
        val sms = "Money   Received.\n\n  Amount:   Tk 1,546.08 \nSender:  +8801711223344 \n" +
            "Transaction ID:  ab99xy12 \n11/12/2026   09:05"

        val parsed = SmsParser.parse("Nagad", sms, 1_700_000_000_000L)

        assertNotNull(parsed)
        assertEquals(PaymentProvider.NAGAD, parsed!!.provider)
        assertEquals("AB99XY12", parsed.trxId)
        assertEquals(1546.08, parsed.amountTk, 0.001)
        assertEquals("01711223344", parsed.senderNumber)
        assertEquals(dhakaMillis("dd/MM/yyyy HH:mm", "11/12/2026 09:05"), parsed.smsTimeMillis)
    }

    @Test
    fun parsesLabelVariantsAndLowercaseTrxId() {
        val variants = listOf(
            "You have received Tk 250.50 from 01812345678. TrxID abc123def at 05/12/2026 10:00",
            "You have received Tk 250.50 from 01812345678. TxnID: abc123def at 05/12/2026 10:00",
            "You have received Tk 250.50 from 01812345678. Trx ID: abc123def at 05/12/2026 10:00",
            "You have received Tk 250.50 from 01812345678. Transaction ID abc123def at 05/12/2026 10:00"
        )

        for (sms in variants) {
            val parsed = SmsParser.parse("bKash", sms, 1_700_000_000_000L)
            assertNotNull("Expected match for: $sms", parsed)
            assertEquals("ABC123DEF", parsed!!.trxId)
            assertEquals(250.50, parsed.amountTk, 0.001)
            assertEquals("01812345678", parsed.senderNumber)
        }
    }

    @Test
    fun parsesBankToBkashNpsbWithoutSenderNumber() {
        val sms = "You have received Tk 2,500.00 from BRAC Bank NPSB. Fee Tk 0.00. " +
            "Balance Tk 4,000.00. TrxID NPSB9876XY at 06/12/2026 15:45"

        val parsed = SmsParser.parse("bKash", sms, 1_700_000_000_000L)

        assertNotNull(parsed)
        assertEquals(PaymentProvider.BKASH, parsed!!.provider)
        assertEquals("NPSB9876XY", parsed.trxId)
        assertEquals(2500.00, parsed.amountTk, 0.001)
        assertNull(parsed.senderNumber)
        assertEquals(dhakaMillis("dd/MM/yyyy HH:mm", "06/12/2026 15:45"), parsed.smsTimeMillis)
    }

    @Test
    fun ignoresOutgoingCashOutAndPaymentSms() {
        val cashOut = "Cash Out Tk 500.00 to 01711111111 successful. Fee Tk 9.25. " +
            "Balance Tk 100.00. TrxID CO1234567 at 05/12/2026 14:00"
        val sendMoney = "You have sent Tk 200.00 to 01711111111. Fee Tk 5.00. " +
            "Balance Tk 800.00. TrxID SM1234567 at 05/12/2026 14:05"
        val payment = "Payment of Tk 350.00 to Merchant XYZ is successful. " +
            "TrxID PM1234567 at 05/12/2026 14:10"

        assertNull(SmsParser.parse("bKash", cashOut, 1_700_000_000_000L))
        assertNull(SmsParser.parse("bKash", sendMoney, 1_700_000_000_000L))
        assertNull(SmsParser.parse("NAGAD", payment, 1_700_000_000_000L))
    }

    @Test
    fun ignoresOtpAndPromoSms() {
        val otp = "Your bKash verification code is 482910. Do not share this OTP with anyone."
        val promo = "Get 20% cashback on Tk 100 mobile recharge! Offer valid till Friday."
        val otpWithTrx = "Your OTP is 123456 for received request. TrxID FAKE123."

        assertNull(SmsParser.parse("bKash", otp, 1_700_000_000_000L))
        assertNull(SmsParser.parse("NAGAD", promo, 1_700_000_000_000L))
        assertNull(SmsParser.parse("bKash", otpWithTrx, 1_700_000_000_000L))
    }

    @Test
    fun genericFallbackParsesUnknownSenderWithIncomingLabels() {
        val sms = "Money Received. Amount: Tk 300.00 Sender: 01911223344 Trx ID: RKT998877"

        val parsed = SmsParser.parse("16216", sms, 1_700_000_000_000L)

        assertNotNull(parsed)
        assertEquals(PaymentProvider.UNKNOWN, parsed!!.provider)
        assertEquals("RKT998877", parsed.trxId)
        assertEquals(300.00, parsed.amountTk, 0.001)
        assertEquals("01911223344", parsed.senderNumber)
    }
}
