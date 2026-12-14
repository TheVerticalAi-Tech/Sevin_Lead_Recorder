package org.fossify.voicerecorder.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessCardParserTest {
    @Test
    fun emailDomainIsNotTakenAsWebsite() {
        val draft = BusinessCardParser.parse("Ravi Kumar\ninfo@sabarimusical.com")
        assertEquals("info@sabarimusical.com", draft.email)
        assertEquals("", draft.website)
    }

    @Test
    fun websiteWithWwwOrKnownEndingIsFound() {
        assertEquals("www.sabarimusicals.com", BusinessCardParser.parse("www.sabarimusicals.com").website)
        assertEquals("avsolutions.co.in", BusinessCardParser.parse("Web: avsolutions.co.in").website)
        assertEquals("example.org", BusinessCardParser.parse("example.org").website)
    }

    @Test
    fun companySuffixIsNotAWebsite() {
        assertEquals("", BusinessCardParser.parse("AV Solutions Pvt.Ltd").website)
    }

    @Test
    fun mobileIsPreferredOverLandlineListedFirst() {
        val draft = BusinessCardParser.parse("Tel: 044-2473 1219\nM: +91 98415 38425")
        assertEquals("+919841538425", draft.number)
    }

    @Test
    fun plusNinetyOneMobileWithoutLabelIsMobile() {
        assertEquals("+919841822558", BusinessCardParser.parse("+91 98418 22558").number)
        assertEquals("+919841538425", BusinessCardParser.parse("+919841538425").number)
    }

    @Test
    fun plainTenDigitMobileGetsCountryCode() {
        assertEquals("+919876543210", BusinessCardParser.parse("98765 43210").number)
    }

    @Test
    fun plusNinetyOneWithAreaCodeIsLandlineAndLosesToMobile() {
        val draft = BusinessCardParser.parse("+91 44 2473 1219\n98415 38425")
        assertEquals("+919841538425", draft.number)
    }

    @Test
    fun faxIsNeverUsedAsThePhone() {
        val draft = BusinessCardParser.parse("Fax: +91 98415 38425\nTel: 044 2473 1219")
        assertEquals("04424731219", draft.number.replace(" ", ""))
    }

    @Test
    fun labelledMobileBeatsPatternWhenSecondNumberIsMobileToo() {
        val draft = BusinessCardParser.parse("Ph: 98415 11111\nMob: 98415 22222")
        assertEquals("+919841511111", draft.number)
    }

    @Test
    fun otherCountryNumberKeepsItsPrefix() {
        assertEquals("+14155550123", BusinessCardParser.parse("+1 415 555 0123").number)
    }

    @Test
    fun labelsAreRemovedBeforeNameAndCompanyDetection() {
        val draft = BusinessCardParser.parse(
            "Muthulingam V\nAV Solutions Pvt. Ltd.\nE: info@sabarimusical.com\n" +
                "M: +91 98415 38425\nW: www.sabarimusicals.com"
        )
        assertEquals("Muthulingam V", draft.name)
        assertEquals("AV Solutions Pvt. Ltd.", draft.company)
        assertEquals("info@sabarimusical.com", draft.email)
        assertEquals("www.sabarimusicals.com", draft.website)
        assertEquals("+919841538425", draft.number)
        assertTrue(draft.address.isEmpty())
    }

    @Test
    fun secondNumberIsCapturedAsAlternate() {
        val draft = BusinessCardParser.parse("Tel: 044-2473 1219\nM: +91 98415 38425")
        assertEquals("+919841538425", draft.number)
        assertEquals("04424731219", draft.alternateNumber)
    }

    @Test
    fun twoMobilesGiveMainAndAlternate() {
        val draft = BusinessCardParser.parse("+91 98415 11111 / +91 98415 22222")
        assertEquals("+919841511111", draft.number)
        assertEquals("+919841522222", draft.alternateNumber)
    }

    @Test
    fun repeatedAndFaxNumbersAreNotAlternates() {
        val draft = BusinessCardParser.parse("M: 98415 11111\nMob: +91 98415 11111\nFax: 044 2473 1219")
        assertEquals("+919841511111", draft.number)
        assertEquals("", draft.alternateNumber)
    }

    @Test
    fun pincodeIsFoundInAllWrittenFormats() {
        assertEquals("600026", BusinessCardParser.parse("Vadapalani, Chennai - 600026").pincode)
        assertEquals("600026", BusinessCardParser.parse("Vadapalani, Chennai - 600 026.").pincode)
        assertEquals("600026", BusinessCardParser.parse("Chennai 600-026").pincode)
    }

    @Test
    fun pincodeLineStaysInTheAddress() {
        val draft = BusinessCardParser.parse("New No.171, Old No.92, Arcot Road\nVadapalani, Chennai - 600 026.")
        assertEquals("600026", draft.pincode)
        assertTrue(draft.address.contains("600 026"))
    }

    @Test
    fun numbersNotStartingWithSixAreNotPincodes() {
        assertEquals("", BusinessCardParser.parse("Mumbai - 400001").pincode)
    }

    @Test
    fun phoneDigitsAreNotMistakenForAPincode() {
        val draft = BusinessCardParser.parse("+91 96000 26123")
        assertEquals("", draft.pincode)
        assertEquals("+919600026123", draft.number)
    }

    @Test
    fun spaceAfterDotInWebsiteIsRepaired() {
        assertEquals("www.sabarimusicals.com", BusinessCardParser.parse("www.sabarimusicals. com").website)
        assertEquals("www.sabarimusicals.com", BusinessCardParser.parse("www. sabarimusicals.com").website)
    }

    @Test
    fun websiteInBracketsOrWithEndingDotIsFound() {
        assertEquals("www.sabarimusicals.com", BusinessCardParser.parse("(www.sabarimusicals.com)").website)
        assertEquals("www.sabarimusicals.com", BusinessCardParser.parse("www.sabarimusicals.com.").website)
    }

    @Test
    fun spacesAroundAtSignAreRepaired() {
        assertEquals("info@sabarimusical.com", BusinessCardParser.parse("info @sabarimusical.com").email)
        assertEquals("info@sabarimusical.com", BusinessCardParser.parse("info@ sabarimusical.com").email)
    }

    @Test
    fun repairedEmailDomainIsNotTakenAsWebsite() {
        val draft = BusinessCardParser.parse("info@ sabarimusical.com")
        assertEquals("", draft.website)
    }

    @Test
    fun splitEmailDomainIsJoined() {
        assertEquals("info@sabarimusical.com", BusinessCardParser.parse("info@sabarimusical .com").email)
    }

    @Test
    fun emailAndWebsiteAreLowerCased() {
        val draft = BusinessCardParser.parse("Info@SabariMusical.Com\nWWW.SABARIMUSICALS.COM")
        assertEquals("info@sabarimusical.com", draft.email)
        assertEquals("www.sabarimusicals.com", draft.website)
    }

    @Test
    fun websitePathKeepsItsCase() {
        assertEquals("www.x.com/Contact-Us", BusinessCardParser.parse("WWW.X.COM/Contact-Us").website)
    }

    @Test
    fun websiteAfterTextAndEmailOnSameLineAreBothFound() {
        val draft = BusinessCardParser.parse("Email: kapil@explorico.in Website: www.explorico.in")
        assertEquals("kapil@explorico.in", draft.email)
        assertEquals("www.explorico.in", draft.website)
    }

    @Test
    fun lineStartingWithNoIsTheAddress() {
        val draft = BusinessCardParser.parse("Ravi Kumar\nNo.34, Anna Salai\nChennai")
        assertEquals("Ravi Kumar", draft.name)
        assertTrue(draft.address.contains("No.34, Anna Salai"))
    }

    @Test
    fun noWithSpaceOrColonAndHashNumbersAreAddresses() {
        assertTrue(BusinessCardParser.parse("No 34 Gandhi Street").address.contains("No 34 Gandhi Street"))
        assertEquals("No 12, Nehru Nagar", BusinessCardParser.parse("No: 12, Nehru Nagar").address)
        assertTrue(BusinessCardParser.parse("#12, Lake View").address.contains("#12, Lake View"))
    }

    @Test
    fun lineStartingWithANumberIsTheAddress() {
        assertTrue(BusinessCardParser.parse("34, MG Road").address.contains("34, MG Road"))
        assertTrue(BusinessCardParser.parse("171/2 Arcot Road").address.contains("171/2 Arcot Road"))
        assertTrue(BusinessCardParser.parse("2nd Floor, Orchid Plaza").address.contains("2nd Floor"))
    }

    @Test
    fun noInTheMiddleOfALineMarksTheAddress() {
        val draft = BusinessCardParser.parse("Muthulingam V\nNew No.171, Old No.92, Vadapalani")
        assertEquals("Muthulingam V", draft.name)
        assertTrue(draft.address.contains("New No.171"))
    }

    @Test
    fun companyStartingWithADigitIsStillTheCompany() {
        val draft = BusinessCardParser.parse("3M India Pvt Ltd\nNo.34, Anna Salai")
        assertEquals("3M India Pvt Ltd", draft.company)
        assertEquals("No.34, Anna Salai", draft.address)
    }

    @Test
    fun phoneLabelWithNoIsNotAnAddress() {
        val draft = BusinessCardParser.parse("Ravi Kumar\nMob No: +91 98415 38425")
        assertEquals("", draft.address)
        assertEquals("+919841538425", draft.number)
    }
}
