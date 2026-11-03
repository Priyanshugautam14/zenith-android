package com.example.data

import java.text.SimpleDateFormat
import java.util.*

enum class Confidence { HIGH, MEDIUM, LOW }

data class ParsedTransaction(
    val type: String, // "Expense", "Income" or "CardPayment" (a credit card bill payment)
    val amount: Double,
    val merchant: String,
    val date: String, // YYYY-MM-DD
    val account: String, // "Bank", "Credit Card" or "Cash"
    val confidence: Confidence = Confidence.HIGH,
    val bank: String? = null, // "HDFC" / "ICICI" when known
    val accountLast4: String? = null,
    val reference: String? = null // UPI / bank reference, used to de-duplicate
)

sealed class ParserResult {
    data class Success(val transaction: ParsedTransaction) : ParserResult()

    /**
     * [ignored] = true means the message was understood and deliberately skipped
     * (OTP, promo, reminder, self-transfer...). false means we could not read a message
     * that looked like a transaction, so a human should look at it.
     */
    data class Failure(val reason: String, val ignored: Boolean = false) : ParserResult()
}

data class ParserConfig(
    /** Your own name as it appears in bank SMS. Transfers to/from these names are hidden. */
    val ownNames: List<String> = listOf("PRIYANSHU GAUTAM"),
    /** Last digits of your other bank accounts. Transfers to these are hidden as self-transfers. */
    val ownAccountSuffixes: List<String> = emptyList()
)

object LocalParserEngine {

    private val I = RegexOption.IGNORE_CASE

    private const val NUM = """([\d,]+(?:\.\d+)?)"""
    private const val DT = """(\d{1,2}[-/](?:\d{1,2}|[A-Za-z]{3})[-/]\d{2,4}|\d{4}-\d{2}-\d{2})"""
    private const val ACC = """[*xX]*(\d{3,4})"""

    // ---------------------------------------------------------------- reject rules

    private val rejectRules: List<Pair<Regex, String>> = listOf(
        Regex("""\b(otp|one[- ]time password|verification code|do not share)\b""", I) to "This is an OTP or security message.",
        Regex("""pre-?approved|voucher|lifetime free|congrats|hurry|claim your|\boffers?\b|apply (now|here|at)|click (here|on)""", I) to "This looks like a promotional message.",
        Regex("""payment of inr [\d,.]+ has been received on your .{0,30}credit card""", I) to "Credit card bill payment, not a new expense or income.",
        Regex("""statement is sent|\bstatement\b|due by|\bis due\b|minimum of|bill generated|total of rs""", I) to "This looks like a bill or statement reminder.",
        Regex("""will be deducted|to be debited|maintain balance""", I) to "This is a reminder about an upcoming payment.",
        Regex("""\b(declined|failed|unsuccessful|insufficient (funds|balance|limit)|could not be processed)\b""", I) to "This transaction did not go through.",
        Regex("""mandate.{0,80}(cancel|revok|paused|created|registered|modified)|standing instructions?.{0,60}(activated|changed|cancel|registered)""", I) to "This is a mandate or standing-instruction update, not a payment.",
        Regex("""spend limit|limit (has been )?(changed|increased|reduced)|pin (changed|reset)|card (has been )?(blocked|activated)|password""", I) to "This is an account or card settings alert.",
        Regex("""(collect|payment) request|requested money""", I) to "This is a payment request, not a completed transaction.",
        Regex("""(activated|changed|cancel\w*|registered).{0,40}standing instructions?""", I) to "This is a mandate or standing-instruction update, not a payment.",
        Regex("""mandate set|has been paused|converted into emi|txn limit|cooling period|w\.e\.f|activating|\blogin\b|\bmpin\b|biometric|transaction limit|changed your device|registration for|loan facility|personal loan|mutual fund|maintenance|e-?mail|calls from|upgrad""", I) to "This is an account notice, not a transaction."
    )

    private fun reject(text: String, sender: String?): ParserResult.Failure? {
        if (sender != null && Regex("""-P$""", I).containsMatchIn(sender.trim())) {
            return ParserResult.Failure("Promotional sender.", ignored = true)
        }
        for ((rule, reason) in rejectRules) {
            if (rule.containsMatchIn(text)) return ParserResult.Failure(reason, ignored = true)
        }
        // Card due-date reminders. Refund/reversal messages also quote "total due", so they are exempt.
        val isRefund = Regex("""\brefund of\b|has been reversed""", I).containsMatchIn(text)
        if (!isRefund && Regex("""\b(total|min(imum)?) due\b""", I).containsMatchIn(text)) {
            return ParserResult.Failure("This looks like a bill or statement reminder.", ignored = true)
        }
        return null
    }

    // ---------------------------------------------------------------- bank templates

    private class Template(val name: String, val regex: Regex, val build: (MatchResult, String) -> ParsedTransaction?)

    private fun tx(
        type: String, amount: String, merchant: String, rawDate: String?, fallbackDate: String,
        account: String, bank: String, last4: String?, ref: String?
    ): ParsedTransaction? {
        val amt = amount.replace(",", "").toDoubleOrNull() ?: return null
        return ParsedTransaction(
            type = type,
            amount = amt,
            merchant = cleanName(merchant),
            date = rawDate?.let { toIsoDate(it) } ?: fallbackDate,
            account = account,
            confidence = Confidence.HIGH,
            bank = bank,
            accountLast4 = last4,
            reference = ref
        )
    }

    private val templates: List<Template> = listOf(
        // HDFC: Sent Rs.250 From HDFC Bank A/C *1234 To Swiggy On 12/05/24 Ref 123   (also "UPI Mandate: Sent ...")
        Template("hdfc-upi-sent",
            Regex("""Sent\s+Rs\.?\s*$NUM\s+from\s+HDFC Bank A/c\s*$ACC\s+to\s+(.+?)\s+(?:on\s+)?$DT(?:\s+Ref\s+(\d+))?""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[3], m.groupValues[4], fd, "Bank", "HDFC", m.groupValues[2], m.groupValues[5].ifBlank { null })
        },
        // ICICI: ICICI Bank Acct XX1234 debited for Rs 100 on 05-Oct-25; NAME credited. UPI:123
        Template("icici-acct-debit",
            Regex("""ICICI Bank Acct\s+XX(\d+)\s+debited for Rs\.?\s*$NUM\s+on\s+$DT;\s*(.+?)\s+credited(?:\.\s*UPI:(\d+))?""", I)) { m, fd ->
            tx("Expense", m.groupValues[2], m.groupValues[4], m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[1], m.groupValues[5].ifBlank { null })
        },
        // ICICI: Acct XX1234 is credited with Rs 100 on 05-Apr-25 from NAME. UPI:123-ICICI Bank.
        Template("icici-acct-credit",
            Regex("""Acct\s+XX(\d+)\s+is credited with Rs\.?\s*$NUM\s+on\s+$DT\s+from\s+(.+?)\.?\s+UPI:(\d+)""", I)) { m, fd ->
            tx("Income", m.groupValues[2], m.groupValues[4], m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[1], m.groupValues[5])
        },
        // ICICI: Account XX113 credited:Rs. 30,601.00 on 31-Oct-24. Info NEFT-N305...-COLLEG. Available Balance...
        Template("icici-acct-credit-info",
            Regex("""Account\s+XX(\d+)\s+credited:\s*Rs\.?\s*$NUM\s+on\s+$DT\.\s*Info\s+(.+?)\.\s*Available""", I)) { m, fd ->
            val info = m.groupValues[4]
            val who = if (Regex("""^(NEFT|IMPS|RTGS)""", I).containsMatchIn(info)) info.substringAfterLast("-") else info
            tx("Income", m.groupValues[2], who, m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[1], null)
        },
        // ICICI card: INR 100 spent using ICICI Bank Card XX1009 on 02-Mar-26 on RELIANCE RETAIL. Avl Limit...
        Template("icici-card-spent",
            Regex("""INR\s+$NUM\s+spent using ICICI Bank Card\s+XX(\d+)\s+on\s+$DT\s+on\s+(.+?)\.\s*Avl""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[4], m.groupValues[3], fd, "Credit Card", "ICICI", m.groupValues[2], null)
        },
        // ICICI card: processed payment of INR 99 to Merchant Google Play, as per Standing Instruction X on 26/10/2026 for ICICI Bank Credit Card 1009
        Template("icici-card-si",
            Regex("""processed payment of INR\s+$NUM\s+to\s+(?:Merchant\s+)?(.+?),\s+as per Standing Instruction\s+\S+\s+on\s+$DT\s+for ICICI Bank Credit Card\s+(\d+)""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[2], m.groupValues[3], fd, "Credit Card", "ICICI", m.groupValues[4], null)
        },
        // ICICI card refund: GOOGLE PLAY refund of Rs 2.00 credited to ICICI Bank Credit Card XX1009 on 02-AUG-26.
        Template("icici-card-refund",
            Regex("""(?:Dear Customer,\s*)?(.+?)\s+refund of Rs\.?\s*$NUM\s+credited to (?:your )?ICICI Bank Credit Card\s+XX(\d+)\s+on\s+$DT""", I)) { m, fd ->
            tx("Income", m.groupValues[2], m.groupValues[1] + " refund", m.groupValues[4], fd, "Credit Card", "ICICI", m.groupValues[3], null)
        },
        // HDFC: Credit Alert! Rs.890.00 credited to HDFC Bank A/c XX3695 on 28-10-26 from VPA *od35@okicici (UPI 630148221949)
        Template("hdfc-credit-alert",
            Regex("""Credit Alert!\s*Rs\.?\s*$NUM\s+credited to HDFC Bank A/c\s*$ACC\s+on\s+$DT\s+from\s+(.+?)\s*\(UPI\s+(\d+)\)""", I)) { m, fd ->
            tx("Income", m.groupValues[1], m.groupValues[4].removePrefix("VPA ").removePrefix("vpa "), m.groupValues[3], fd, "Bank", "HDFC", m.groupValues[2], m.groupValues[5])
        },
        // HDFC: HDFC Bank:Rs. 20000.00 debited from a/c *3695 on 24/10/26 to a/c **1088 (UPI Ref No. 123)
        Template("hdfc-acct-to-acct",
            Regex("""HDFC Bank:\s*Rs\.?\s*$NUM\s+debited from a/c\s*$ACC\s+on\s+$DT\s+to a/c\s*[*xX]*(\d+)\s*\(UPI Ref No\.?\s*(\d+)\)""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], "A/c ${m.groupValues[4]}", m.groupValues[3], fd, "Bank", "HDFC", m.groupValues[2], m.groupValues[5])
        },
        // HDFC: UPI ATM Withdrawal:Rs.4000. From:HDFC Bank A/c 3695 At:SBI ATM CASH ATM UPI RRN:123 on 31/08/26
        Template("hdfc-atm",
            Regex("""UPI ATM Withdrawal:\s*Rs\.?\s*$NUM\.?\s*From:\s*HDFC Bank A/c\s*$ACC\s+At:(.+?)\s+UPI RRN:(\d+)\s+on\s+$DT""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], "ATM withdrawal", m.groupValues[5], fd, "Bank", "HDFC", m.groupValues[2], m.groupValues[4])
        },
        // ICICI (older card format): INR 666.00 spent on ICICI Bank Card XX1009 on 28-Jun-24 at JIO PLATFORMS L. Avl Lmt...
        Template("icici-card-spent-old",
            Regex("""INR\s+$NUM\s+spent on ICICI Bank Card\s+XX(\d+)\s+on\s+$DT\s+at\s+(.+?)\.\s*Avl""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[4], m.groupValues[3], fd, "Credit Card", "ICICI", m.groupValues[2], null)
        },
        // ICICI (older account format): ICICI Bank Acc XX113 debited Rs. 1,000.00 on 16-Mar-26 NFS*CASH WDL*. Avb Bal ...
        Template("icici-acct-debit-info",
            Regex("""ICICI Bank Acc(?:t)?\s+X+(\d+)\s+debited\s+Rs\.?\s*$NUM\s+on\s+$DT\s*(.*?)\.\s*(?:Avb|Avl|Available)""", I)) { m, fd ->
            val info = m.groupValues[4]
            val what = when {
                Regex("""CASH WDL|ATM""", I).containsMatchIn(info) -> "ATM withdrawal"
                Regex("""^(Info)?BIL""", I).containsMatchIn(info) -> "Bill payment"
                info.isBlank() -> "Bank debit"
                else -> info
            }
            tx("Expense", m.groupValues[2], what, m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[1], null)
        },
        // ICICI account to account: ICICI Bank Acct XXX113 debited with INR 10000.00 on 05-Apr-26. Acct XXX901 credited.UPI:123
        Template("icici-acct-to-acct",
            Regex("""ICICI Bank Acct\s+X+(\d+)\s+debited with INR\s+$NUM\s+on\s+$DT\.\s*Acct\s+X+(\d+)\s+credited\.?\s*(?:UPI:(\d+))?""", I)) { m, fd ->
            tx("Expense", m.groupValues[2], "A/c ${m.groupValues[4]}", m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[1], m.groupValues[5].ifBlank { null })
        },
        // ICICI card SI (variant): successfully processed the payment of INR 149.00 for HOTSTAR, as per the Standing Instruction X, on 29/05/2024 for your ICICI Bank Credit Card 1009
        Template("icici-card-si-2",
            Regex("""processed the payment of\s+(?:INR|Rs\.?)\s*$NUM\s+for\s+(.+?)\s*,\s+as per the Standing Instruction\s+\S+,?\s+on\s+$DT\s+for your ICICI Bank Credit Card\s+(?:XX)?(\d+)""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[2], m.groupValues[3], fd, "Credit Card", "ICICI", m.groupValues[4], null)
        },
        // ICICI autopay from account: Rs 1.00 debited from ICICI Bank Savings Account XX113 on 03-Feb-26 towards Ketto for Autopay...
        Template("icici-acct-autopay",
            Regex("""(?:Rs\.?|INR)\s*$NUM\s+debited from ICICI Bank Savings Account\s+X+(\d+)\s+on\s+$DT\s+towards\s+(.+?)\s+for Autopay""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[4], m.groupValues[3], fd, "Bank", "ICICI", m.groupValues[2], null)
        },
        // ICICI autopay: Your account has been successfully debited with Rs 199.00 on 03-Oct-24 towards Disney Hotstar for Autopay
        Template("icici-acct-autopay-2",
            Regex("""debited with (?:Rs\.?|INR)\s*$NUM\s+on\s+$DT\s+towards\s+(.+?)\s+for Autopay""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[3], m.groupValues[2], fd, "Bank", "ICICI", null, null)
        },
        // ICICI card reversal: your transaction of INR 2,172.00 on ICICI Bank Credit Card XX1009 at MYNTRA dated 21-Dec-25 ... has been reversed
        Template("icici-card-reversal",
            Regex("""your transaction of (?:INR|Rs\.?)\s*$NUM\s+on ICICI Bank Credit Card\s+XX(\d+)\s+at\s+(.+?)\s+dated\s+$DT.*has been reversed""", I)) { m, fd ->
            tx("Income", m.groupValues[1], m.groupValues[3] + " reversal", m.groupValues[4], fd, "Credit Card", "ICICI", m.groupValues[2], null)
        },
        // ICICI eazypay: you have made a payment of Rs. 1000.00 to SOME NAME vide ICICI Bank eazypay reference ID 123
        Template("icici-eazypay",
            Regex("""made a payment of Rs\.?\s*$NUM\s+to\s+(.+?)\s+vide ICICI Bank eazypay reference ID\s+(\d+)""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[2], null, fd, "Bank", "ICICI", null, m.groupValues[3])
        },
        // HDFC debit card: Spent Rs.31658.1 From HDFC Bank Card x2235 At CROMA On 2026-03-30:21:34:08 Bal Rs...
        Template("hdfc-card-spent",
            Regex("""Spent\s+Rs\.?\s*$NUM\s+from HDFC Bank Card\s*$ACC\s+at\s+(.+?)\s+on\s+$DT""", I)) { m, fd ->
            tx("Expense", m.groupValues[1], m.groupValues[3], m.groupValues[4], fd, "Bank", "HDFC", m.groupValues[2], null)
        },
        // HDFC: INR 37,568.00 deposited in HDFC Bank A/c XX3695 on 28-NOV-25 for A2AINT01- EMPLOYER- Salary- ...Avl bal
        Template("hdfc-deposit",
            Regex("""INR\s+$NUM\s+deposited in HDFC Bank A/c\s*$ACC\s+on\s+$DT\s+for\s+(.+?)\.\s*Avl""", I)) { m, fd ->
            val parts = m.groupValues[4].split(Regex("""\s*-\s*""")).filter { it.isNotBlank() }
            val who = parts.getOrNull(1) ?: parts.firstOrNull() ?: "Deposit"
            tx("Income", m.groupValues[1], who, m.groupValues[3], fd, "Bank", "HDFC", m.groupValues[2], null)
        }
    )

    // ---------------------------------------------------------------- public entry

    fun parseMessage(
        text: String,
        sender: String? = null,
        receivedAtMillis: Long? = null,
        config: ParserConfig = ParserConfig()
    ): ParserResult {
        if (text.isBlank()) return ParserResult.Failure("Message is empty")
        val cleanText = text.replace(Regex("""\s+"""), " ").trim()

        parseCardPayment(cleanText, receivedAtMillis)?.let { return it }
        reject(cleanText, sender)?.let { return it }

        val fallbackDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(receivedAtMillis ?: System.currentTimeMillis()))

        var result: ParsedTransaction? = null
        for (t in templates) {
            val m = t.regex.find(cleanText) ?: continue
            result = t.build(m, fallbackDate)
            if (result != null) break
        }
        if (result == null) {
            when (val generic = parseGeneric(cleanText, fallbackDate)) {
                is ParserResult.Failure -> return generic
                is ParserResult.Success -> result = generic.transaction
            }
        }

        val toOwnAccount = Regex("""^A/c (\d+)$""").find(result.merchant)?.groupValues?.get(1)
            ?.let { d -> config.ownAccountSuffixes.any { d.endsWith(it) || it.endsWith(d) } } == true
        if (toOwnAccount || isOwnName(result.merchant, config.ownNames)) {
            return ParserResult.Failure("Transfer between your own accounts, hidden.", ignored = true)
        }
        return ParserResult.Success(result)
    }

    // ---------------------------------------------------------------- credit card bill payments

    // "Payment of INR 5,000.00 has been received on your HDFC Bank Credit Card ending 1234 ..."
    // "Thank you for the payment of Rs 5,000 towards your ICICI Bank Credit Card XX1009 ..."
    private val cardPaymentRegex = listOf(
        Regex("""payment of\s+(?:INR|Rs\.?|₹)\s*$NUM\s+(?:has been |is |was )?(?:successfully )?(?:received|credited|posted)\s+(?:on|to|towards)\s+your\b.{0,40}?credit card""", I),
        Regex("""thank you for (?:the |your )?payment of\s+(?:INR|Rs\.?|₹)\s*$NUM\b.{0,60}?credit card""", I),
        Regex("""received (?:a )?payment of\s+(?:INR|Rs\.?|₹)\s*$NUM\b.{0,60}?credit card""", I)
    )

    /** A bill payment you made to your credit card. Shown as a card payment, never as an expense or income. */
    private fun parseCardPayment(text: String, receivedAtMillis: Long?): ParserResult? {
        if (Regex("""\b(otp|one[- ]time password|verification code)\b""", I).containsMatchIn(text)) return null
        if (Regex("""\b(spent|purchase|refund|reversed|declined|failed)\b""", I).containsMatchIn(text)) return null
        val m = cardPaymentRegex.firstNotNullOfOrNull { it.find(text) } ?: return null
        val amount = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val fallbackDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(receivedAtMillis ?: System.currentTimeMillis()))
        val date = Regex(DT).findAll(text).mapNotNull { toIsoDate(it.groupValues[1]) }.firstOrNull() ?: fallbackDate
        val bank = when {
            text.contains("ICICI", ignoreCase = true) -> "ICICI"
            text.contains("HDFC", ignoreCase = true) -> "HDFC"
            else -> null
        }
        val last4 = Regex("""(?:ending|card(?:\s+(?:no\.?|account))?|xx|x+)\s*[*xX]*(\d{4})\b""", I).find(text)?.groupValues?.get(1)
        return ParserResult.Success(
            ParsedTransaction("CardPayment", amount, "Credit card bill payment", date, "Credit Card", Confidence.HIGH, bank, last4, null)
        )
    }

    // ---------------------------------------------------------------- generic fallback

    private val amountRegex = Regex("""(?:(?<![A-Za-z])(?:Rs|INR)(?![A-Za-z])\.?|₹)\s*(\d[\d,]*(?:\.\d+)?)""", I)
    private val balanceWords = Regex("""(bal|balance|limit|avl|available|minimum|total)\W{0,12}$""", I)

    private fun parseGeneric(cleanText: String, fallbackDate: String): ParserResult {
        if (Regex("""https?://|\b[a-z0-9-]+\.(co|io|in|com|bank\.in)/""", I).containsMatchIn(cleanText)) {
            return ParserResult.Failure("Message contains a link and matches no known bank format.", ignored = true)
        }
        // Amount: first amount that is not a balance / limit figure
        val amountStr = amountRegex.findAll(cleanText)
            .firstOrNull { m ->
                val before = cleanText.substring(maxOf(0, m.range.first - 20), m.range.first)
                !balanceWords.containsMatchIn(before)
            }?.groupValues?.get(1)?.replace(",", "")
        val amount = amountStr?.toDoubleOrNull() ?: return ParserResult.Failure("No transaction amount found, so this is not a transaction.", ignored = true)

        // Type
        val isExpense = Regex(
            """\b(debited|debit|spent|sent|paid|payment of|withdrawn|withdrawal|purchase|purchased|transferred|dr)\b""", I
        ).containsMatchIn(cleanText)
        val isIncome = Regex(
            """\b(credited|credit|received|deposited|refund|refunded|reversed|reversal|cr)\b""", I
        ).containsMatchIn(cleanText)
        if (!isExpense && !isIncome) {
            return ParserResult.Failure("Could not determine if this was money spent or received.")
        }
        val type = if (isIncome && !Regex("""\b(debited|debit)\b""", I).containsMatchIn(cleanText)) "Income" else "Expense"

        // Merchant: try patterns in priority order
        val merchant = findMerchant(cleanText)

        // Date
        val rawDate = Regex(DT).find(cleanText)?.groupValues?.get(1)
        val date = rawDate?.let { toIsoDate(it) } ?: fallbackDate

        // Account
        val account = when {
            Regex("""\bcash\b""", I).containsMatchIn(cleanText) -> "Cash"
            cleanText.contains("Credit Card", ignoreCase = true) || cleanText.contains("card end", ignoreCase = true) -> "Credit Card"
            else -> "Bank"
        }
        val bank = when {
            cleanText.contains("ICICI", ignoreCase = true) -> "ICICI"
            cleanText.contains("HDFC", ignoreCase = true) -> "HDFC"
            else -> null
        }
        val last4 = Regex("""(?:a/c|acct|account|card)\s*(?:no\.?)?\s*[*xX]*(\d{3,4})""", I).find(cleanText)?.groupValues?.get(1)

        val confidence = if (merchant == null) Confidence.LOW else Confidence.MEDIUM
        return ParserResult.Success(
            ParsedTransaction(type, amount, merchant ?: "Merchant", date, account, confidence, bank, last4, null)
        )
    }

    private fun findMerchant(text: String): String? {
        val stop = Regex("""\s+(?:on\s|at\s|ref\b|upi\b|avl\b|bal\b|via\b|using\b|vide\b|rrn\b|for autopay|\d)|[.;(,]""", I)
        // "to X" / "towards X" but never "to your a/c"
        Regex("""\b(?:to|towards)\s+(?!your\b|a/c\b|ac\b|acct\b|account\b|card\b)""", I).find(text)?.let { m ->
            val after = text.substring(m.range.last + 1)
            val cut = stop.find(after)?.range?.first ?: after.length
            val name = cleanName(after.substring(0, cut))
            if (name.isNotBlank()) return name
        }
        // "from X"
        Regex("""\bfrom\s+(?!your\b|a/c\b|ac\b|acct\b|account\b|hdfc\b|icici\b)""", I).find(text)?.let { m ->
            val after = text.substring(m.range.last + 1)
            val cut = Regex("""[.;(]|\s+(?:on\s|ref\b|upi\b|avl\b)""", I).find(after)?.range?.first ?: after.length
            val name = cleanName(after.substring(0, cut))
            if (name.isNotBlank()) return name
        }
        // "at X" / "on X" after spent
        Regex("""\b(?:spent|purchase|purchased)\b.*?\b(?:at|on)\s+(?!\d)""", I).find(text)?.let { m ->
            val after = text.substring(m.range.last + 1)
            val cut = Regex("""[.;(]|\s+(?:ref\b|avl\b|bal\b)""", I).find(after)?.range?.first ?: after.length
            val name = cleanName(after.substring(0, cut))
            if (name.isNotBlank()) return name
        }
        // "debited ...; NAME credited"
        Regex(""";\s*(.+?)\s+credited""", I).find(text)?.let { return cleanName(it.groupValues[1]) }
        return null
    }

    // ---------------------------------------------------------------- helpers

    private fun cleanName(raw: String): String {
        var s = raw.replace(Regex("""\s+"""), " ").trim().trim('.', ',', ';', ':', '-', '*').trim()
        s = s.split(" UPI:")[0].split(" Ref:")[0].split(" Avl:")[0].trim()
        return s.take(40)
    }

    private fun isOwnName(merchant: String, ownNames: List<String>): Boolean {
        val m = letters(merchant)
        if (m.length < 8) return false
        return ownNames.any { own ->
            val o = letters(own)
            o.length >= 8 && (o.startsWith(m) || m.startsWith(o))
        }
    }

    private fun letters(s: String): String =
        s.uppercase(Locale.ROOT)
            .replace(Regex("""\b(MR|MRS|MS|MISS|SHRI|SMT)\b"""), " ")
            .replace(Regex("""[^A-Z]"""), "")

    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** Handles dd/MM/yy, dd-MM-yyyy, dd-Mon-yy, yyyy-MM-dd. Returns null when it is not a real date. */
    fun toIsoDate(raw: String): String? {
        Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(raw)?.let { m ->
            return validIso(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        val m = Regex("""^(\d{1,2})[-/]([A-Za-z]{3}|\d{1,2})[-/](\d{2,4})""").find(raw) ?: return null
        val day = m.groupValues[1].toInt()
        val monthRaw = m.groupValues[2]
        val month = monthRaw.toIntOrNull() ?: (monthNames.indexOf(monthRaw.lowercase(Locale.ROOT)) + 1)
        var year = m.groupValues[3].toInt()
        if (m.groupValues[3].length <= 2) year += 2000
        return validIso(year, month, day)
    }

    private fun validIso(year: Int, month: Int, day: Int): String? {
        if (month !in 1..12 || day < 1) return null
        val cal = GregorianCalendar(year, month - 1, 1)
        if (day > cal.getActualMaximum(Calendar.DAY_OF_MONTH)) return null
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }
}
