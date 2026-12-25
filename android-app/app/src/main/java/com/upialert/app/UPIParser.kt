package com.upialert.app

import java.util.Locale
import java.util.regex.Pattern

object UPIParser {

    data class ParseResult(
        val username: String,
        val amount: Double,
        val currency: String = "INR",
        val isSuccessfulPayment: Boolean = true
    )

    // Known package identifiers
    const val PKG_BHIM = "in.org.npci.upiapp"
    const val PKG_GPAY = "com.google.android.apps.nbu.paisa.user"
    const val PKG_PHONEPE = "com.phonepe.app"
    const val PKG_PAYTM = "net.one97.paytm"
    const val PKG_CRED = "com.dreamplug.androidapp"

    fun parseNotification(packageName: String, title: String?, text: String?): ParseResult? {
        val cleanTitle = (title ?: "").trim()
        val cleanText = (text ?: "").trim()
        val rawCombined = if (cleanTitle.isNotEmpty() && cleanText.lowercase(Locale.ROOT).startsWith(cleanTitle.lowercase(Locale.ROOT))) {
            cleanText
        } else {
            "$cleanTitle $cleanText"
        }
        val combined = rawCombined.replace(Regex("\\s+"), " ").trim()
        if (combined.isEmpty()) return null

        val lower = combined.lowercase(Locale.ROOT)

        // Always ignore payment requests, autopay mandates, due reminders, and explicit outgoing headers
        if (lower.contains("requested money") || lower.contains("payment request") ||
            lower.contains("collect request") || lower.contains("requested ₹") ||
            lower.contains("requested rs") || lower.contains("requested inr") ||
            lower.contains("bill due") || lower.contains("autopay") ||
            lower.startsWith("money sent") || lower.startsWith("you sent") ||
            lower.startsWith("you paid") || lower.startsWith("payment sent")) {
            return null
        }

        // Ignore outgoing / debit messages unless explicit incoming credit/received keyword is present
        val hasIncomingKeyword = lower.contains("received") || lower.contains("credited") ||
            lower.contains("sent you") || lower.contains("paid you") ||
            lower.contains("to your") || lower.contains("in your")
        if ((lower.contains("paid to") || lower.contains("debited from") || lower.contains("debited with") ||
             lower.contains("sent to") || lower.contains("transferred to")) && !hasIncomingKeyword) {
            return null
        }

        // Strip common notification title headers (including repeated ones) so sender names stay pure
        val body = combined.replaceFirst(
            Regex("(?i)^(?:(?:money\\s+received|payment\\s+received|credit\\s+alert|upi\\s+alert|payment\\s+alert|you\\s+received\\s+money|received\\s+money)[:\\s\\-!|]+)+"),
            ""
        ).trim().ifEmpty { combined }

        // 1. Try BHIM specific parser
        val bhimResult = parseBHIM(body) ?: parseBHIM(combined)
        if (bhimResult != null) return bhimResult

        // 2. Try Google Pay
        val gpayResult = parseGooglePay(body) ?: parseGooglePay(combined)
        if (gpayResult != null) return gpayResult

        // 3. Try PhonePe
        val phonePeResult = parsePhonePe(body, hasIncomingKeyword) ?: parsePhonePe(combined, hasIncomingKeyword)
        if (phonePeResult != null) return phonePeResult

        // 4. Try Paytm
        val paytmResult = parsePaytm(body) ?: parsePaytm(combined)
        if (paytmResult != null) return paytmResult

        // 5. Try General Robust UPI / Bank SMS pattern
        return parseGenericUPI(combined)
    }

    /**
     * BHIM (Classic & BHIM 3.0):
     * - "Received INR 100.00 in your State Bank Of India account(XX0614) from RAJUALIKHAN (rjkhan@upi). For further details..."
     * - "Received payment of ₹100.00 from RAHUL"
     * - "₹100.00 received from RAHUL via UPI"
     * - "You received ₹100 from RAHUL"
     * - "Received Rs. 500.00 From: RAJUALIKHAN"
     */
    private fun parseBHIM(combined: String): ParseResult? {
        // Pattern 1: Received/credited [payment of/with/by/for/of] (INR|₹|Rs) (amount) ... from[:] (NAME)
        val p1 = Pattern.compile(
            "(?:received|credited)\\s+(?:payment\\s+of\\s+|an\\s+amount\\s+of\\s+|with\\s+|by\\s+|for\\s+|of\\s+)?(?:INR|₹|Rs\\.?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?).*?\\s+from:?\\s+([A-Za-z0-9\\s_.\\-]+?)(?:\\s*\\(|\\.\\s|\\.\\.\\.|\\.\\s*$|\\s+on\\s|\\s+via\\s|\\s+in\\s|\\s+for\\s|\\s*$)",
            Pattern.CASE_INSENSITIVE
        )
        val m1 = p1.matcher(combined)
        if (m1.find()) {
            val amount = cleanAmount(m1.group(1)) ?: return null
            val user = cleanName(m1.group(2))
            return ParseResult(username = user, amount = amount)
        }

        // Pattern 2: (INR|₹|Rs) (amount) [has been] received/credited ... from[:] (NAME)
        val p2 = Pattern.compile(
            "(?:INR|₹|Rs\\.?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)\\s*(?:has\\s+been\\s+)?(?:received|credited).*?\\s+from:?\\s+([A-Za-z0-9\\s_.\\-]+?)(?:\\s*\\(|\\.\\s|\\.\\.\\.|\\.\\s*$|\\s+on\\s|\\s+via\\s|\\s*$)",
            Pattern.CASE_INSENSITIVE
        )
        val m2 = p2.matcher(combined)
        if (m2.find()) {
            val amount = cleanAmount(m2.group(1)) ?: return null
            val user = cleanName(m2.group(2))
            return ParseResult(username = user, amount = amount)
        }

        // Pattern 3: (NAME) sent you / paid you (INR|₹|Rs) (amount)
        val p3 = Pattern.compile(
            "([A-Za-z0-9\\s_.\\-]+?)\\s+(?:sent\\s+you|paid\\s+you|has\\s+sent\\s+you)\\s*(?:INR|₹|Rs\\.?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE
        )
        val m3 = p3.matcher(combined)
        if (m3.find()) {
            val user = cleanName(m3.group(1))
            val amount = cleanAmount(m3.group(2)) ?: return null
            return ParseResult(username = user, amount = amount)
        }

        return null
    }

    /**
     * Google Pay:
     * - "You received ₹100 from Rahul Kumar"
     * - "Rahul Kumar sent you ₹100"
     */
    private fun parseGooglePay(combined: String): ParseResult? {
        val p1 = Pattern.compile("received\\s*(?:₹|INR|Rs\\.?)\\s*([0-9,.]+)\\s*from\\s*([A-Za-z0-9\\s]+?)(?:\\s*\\(|\\.|\\s+on|\\s+via|\\s*$)", Pattern.CASE_INSENSITIVE)
        val m1 = p1.matcher(combined)
        if (m1.find()) {
            val amount = cleanAmount(m1.group(1)) ?: return null
            val user = cleanName(m1.group(2))
            return ParseResult(username = user, amount = amount)
        }

        val p2 = Pattern.compile("([A-Za-z0-9\\s]+?)\\s*sent you\\s*(?:₹|INR|Rs\\.?)\\s*([0-9,.]+)", Pattern.CASE_INSENSITIVE)
        val m2 = p2.matcher(combined)
        if (m2.find()) {
            val user = cleanName(m2.group(1))
            val amount = cleanAmount(m2.group(2)) ?: return null
            return ParseResult(username = user, amount = amount)
        }

        return null
    }

    /**
     * PhonePe:
     * - "₹100 received from RAHUL via UPI"
     * - "Payment of ₹100 received from Rahul"
     * - "RAJU ALI KHAN has sent ₹20 to your bank account State Bank of India-0614"
     */
    private fun parsePhonePe(combined: String, hasIncomingKeyword: Boolean): ParseResult? {
        val p1 = Pattern.compile("(?:₹|INR|Rs\\.?)\\s*([0-9,.]+)\\s*received from\\s*([A-Za-z0-9\\s_.\\-]+?)(?:\\s*\\(|\\s+via|\\.|\\s*$)", Pattern.CASE_INSENSITIVE)
        val m1 = p1.matcher(combined)
        if (m1.find()) {
            val amount = cleanAmount(m1.group(1)) ?: return null
            val user = cleanName(m1.group(2))
            return ParseResult(username = user, amount = amount)
        }

        if (hasIncomingKeyword) {
            val p2 = Pattern.compile(
                "^([A-Za-z0-9\\s_.\\-]+?)\\s+(?:has\\s+)?(?:sent|paid)\\s+(?:you\\s+)?(?:₹|INR|Rs\\.?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)(?:\\s+to\\s|\\s+in\\s|\\s*$)",
                Pattern.CASE_INSENSITIVE
            )
            val m2 = p2.matcher(combined)
            if (m2.find()) {
                val candidate = m2.group(1)?.trim() ?: ""
                val lowerCandidate = candidate.lowercase(Locale.ROOT)
                if (candidate.isNotEmpty() && lowerCandidate != "you" && lowerCandidate != "i") {
                    val user = cleanName(candidate)
                    val amount = cleanAmount(m2.group(2)) ?: return null
                    return ParseResult(username = user, amount = amount)
                }
            }
        }

        return null
    }

    /**
     * Paytm:
     * - "Received ₹100 from Rahul Kumar"
     * - "Money Received: ₹100 from Rahul"
     */
    private fun parsePaytm(combined: String): ParseResult? {
        val p1 = Pattern.compile("(?:received|money received:?)\\s*(?:₹|INR|Rs\\.?)\\s*([0-9,.]+)\\s*from\\s*([A-Za-z0-9\\s]+?)(?:\\s*\\(|\\.|\\s*$)", Pattern.CASE_INSENSITIVE)
        val m1 = p1.matcher(combined)
        if (m1.find()) {
            val amount = cleanAmount(m1.group(1)) ?: return null
            val user = cleanName(m1.group(2))
            return ParseResult(username = user, amount = amount)
        }

        return null
    }

    /**
     * Generic UPI & Bank SMS Fallback
     */
    fun parseGenericUPI(text: String): ParseResult? {
        val lower = text.lowercase(Locale.ROOT)
        if (!lower.contains("credited") && !lower.contains("received") &&
            !lower.contains("sent you") && !lower.contains("paid you") &&
            !lower.contains("money added")) {
            return null
        }

        // Amount regex
        val amountPattern = Pattern.compile("(?:₹|INR|Rs\\.?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE)
        val amountMatcher = amountPattern.matcher(text)
        if (!amountMatcher.find()) return null

        val amount = cleanAmount(amountMatcher.group(1)) ?: return null

        // Try extracting sender
        var username = "UPI Supporter"
        val fromPattern = Pattern.compile("(?:from|by):?\\s+([A-Za-z0-9\\s_.\\-]{2,35}?)(?:\\s*\\(|\\s+on\\s|\\s+via\\s|\\s+ref|\\s+UPI|\\.\\s|\\.\\.\\.|\\.\\s*$|$)", Pattern.CASE_INSENSITIVE)
        val fromMatcher = fromPattern.matcher(text)
        if (fromMatcher.find()) {
            val candidate = cleanName(fromMatcher.group(1))
            val candidateLower = candidate.lowercase(Locale.ROOT)
            if (candidate.isNotEmpty() && candidate.length > 1 &&
                !candidateLower.contains("bank") &&
                !candidateLower.contains("account") &&
                !candidateLower.contains("state bank")) {
                username = candidate
            }
        }

        return ParseResult(username = username, amount = amount)
    }

    private fun cleanAmount(raw: String?): Double? {
        if (raw.isNullOrEmpty()) return null
        return try {
            raw.replace(",", "").toDouble()
        } catch (e: Exception) {
            null
        }
    }

    private fun cleanName(raw: String?): String {
        if (raw.isNullOrEmpty()) return "Anonymous"
        var cleaned = raw.trim()
            .replace(Regex("(?i)\\s*\\(.*\\)"), "") // Remove parentheses like (rjkhan@upi)
            .replace(Regex("(?i)\\s+via\\s+.*"), "")
            .replace(Regex("(?i)\\s+UPI.*"), "")
            .replace(Regex("(?i)\\s+ref.*"), "")
            .replace(Regex("[.,;!_\\-+]"), " ")
            .trim()

        if (cleaned.isEmpty()) return "UPI Supporter"

        // Handle PascalCase / CamelCase (e.g. RajuAliKhan -> Raju Ali Khan)
        cleaned = cleaned.replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")

        // If name already contains spaces, format as Title Case
        if (cleaned.contains(" ")) {
            return cleaned.split("\\s+".toRegex()).filter { it.isNotEmpty() }.joinToString(" ") { word ->
                if (word.length <= 1) word.toUpperCase()
                else word.substring(0, 1).toUpperCase() + word.substring(1).toLowerCase()
            }
        }

        // Universal dictionary tokenizer for unspaced compound names
        val lower = cleaned.toLowerCase()
        val dict = setOf(
            "sharma", "verma", "gupta", "singh", "kumar", "khan", "patel", "yadav", "mishra", "pandey", "tiwari", 
            "dubey", "shukla", "tripathi", "pathak", "chaubey", "dwivedi", "jha", "mandal", "paswan", "thakur", 
            "chaudhary", "choudhury", "malik", "mallick", "ansari", "ahmed", "ahmad", "hussain", "husain", "sheikh", 
            "shaikh", "alam", "raza", "khatun", "khatoon", "parveen", "begum", "siddiqui", "bano", "akhtar", 
            "shah", "jain", "agarwal", "agrawal", "mittal", "bansal", "goyal", "saxena", "bhatnagar", "srivastava", 
            "mathur", "kulshrestha", "rastogi", "nigam", "sinha", "ghosh", "mukherjee", "banerjee", "chatterjee", 
            "ganguly", "bhattacharya", "pal", "chandra", "dutta", "chakraborty", "mitra", "sengupta", "dasgupta", 
            "majumdar", "bhowmick", "saha", "halder", "barman", "paul", "biswas", "roy", "ray", "sarkar", "mondal", 
            "adiga", "rao", "murthy", "hegde", "bhat", "shetty", "rai", "gowda", "naidu", "chowdary", "reddy", 
            "nair", "pillai", "menon", "kurup", "panicker", "nambiar", "iyer", "iyengar", "deshmukh", "patil", 
            "pawar", "kadam", "shinde", "gaikwad", "chavan", "more", "salunkhe", "jadhav", "bhosale", "sawant", 
            "kohli", "pandya", "gill", "jaiswal", "pant", "dhoni", "rahane", "pujara", "ashwin", "bumrah", "shami", 
            "siraj", "kuldeep", "chahal", "tewatia", "samson", "kishan", "rathi", "badoni", "varma", "mehta", 
            "joshi", "bose", "kaur", "devi", "prasad", "prakash", "narayan", "swamy", "swami", "nathan", "mani",
            "ali", "kumar", "singh", "raj", "chand", "chandra", "nath", "kant", "lal", "ram", "dev", "das", "pal", 
            "deep", "preet", "meet", "jeet", "inder", "ender", "wati", "rani", "sen",
            "raju", "rahul", "amit", "rohit", "mohd", "md", "syed", "aman", "vikas", "vikram", "priya", "neha", 
            "pooja", "anil", "sunil", "deepak", "sanjay", "ajay", "vijay", "rajesh", "suresh", "manoj", "dinesh", 
            "santosh", "pankaj", "ashok", "mukesh", "kamlesh", "sachin", "vinod", "dhanraj", "harsh", "harshit", 
            "ankit", "tarun", "sahil", "akash", "abhishek", "ayush", "sourabh", "saurabh", "shivam", "subhash", 
            "prashant", "gaurav", "mayank", "kunal", "nikhil", "vivek", "mayur", "alok", "arun", "varun", "karan", 
            "chetan", "naveen", "praveen", "rakesh", "naresh", "mahesh", "umesh", "hemant", "jay", "dev", "ram", 
            "krishna", "radhe", "gopal", "govind", "madhav", "vishnu", "shiva", "ganesh", "surya", "om", "arif", 
            "asif", "salman", "aamir", "amir", "shahrukh", "irfan", "farhan", "zaheer", "wasim", "danish", "adnan", 
            "faizan", "sohail", "suhail", "sameer", "samir", "rizwan", "nadeem", "imran", "tariq", "zubair", 
            "rehan", "virat", "hardik", "rishabh", "shubman", "yashasvi", "sanju", "ishan", "jasprit", "mohammed"
        )

        for (i in 3..(lower.length - 3)) {
            val p1 = lower.substring(0, i)
            val rest = lower.substring(i)

            // 3 parts
            for (j in 2..(rest.length - 2)) {
                val p2 = rest.substring(0, j)
                val p3 = rest.substring(j)
                if (dict.contains(p1) && dict.contains(p2) && dict.contains(p3)) {
                    return listOf(p1, p2, p3).joinToString(" ") { it.capitalize() }
                }
            }

            // 2 parts
            if (dict.contains(p1) && dict.contains(rest)) {
                return listOf(p1, rest).joinToString(" ") { it.capitalize() }
            }
        }

        // Fallback: Title case single word
        return cleaned.substring(0, 1).toUpperCase() + cleaned.substring(1).toLowerCase()
    }
}
