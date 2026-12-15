package com.isitworthit.app

import com.isitworthit.app.ui.FieldKind
import com.isitworthit.app.ui.FormField
import com.isitworthit.app.ui.centsText
import com.isitworthit.app.ui.copyRules
import com.isitworthit.app.ui.formBody
import com.isitworthit.app.ui.formValid
import com.isitworthit.app.ui.numberText
import com.isitworthit.app.ui.parseCents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormTest {
    @Test
    fun amountsAndNumbers() {
        assertEquals(1299, parseCents("12,99"))
        assertEquals(1299, parseCents("12.99"))
        assertNull(parseCents("-1"))
        assertNull(parseCents("abc"))
        assertEquals("12,05", centsText(1205))
        assertEquals("", centsText(null))
        assertEquals("2", numberText(2.0))
        assertEquals("2,5", numberText(2.5))
    }

    @Test
    fun bodyHasTypedValuesAndNullForBlanks() {
        val fields = listOf(
            FormField("name", "Name", required = true),
            FormField("price_cents", "Price", FieldKind.Money),
            FormField("store", "Store"),
            FormField("hardware_id", "Device", FieldKind.Id),
            FormField("won", "Won", FieldKind.Switch),
            FormField("hidden", "Hidden", visible = { false }),
        )
        val values = mapOf("name" to " Hades ", "price_cents" to "9,50", "hardware_id" to "3", "hidden" to "x")
        assertTrue(formValid(fields, values))
        assertFalse(formValid(fields, values + ("name" to " ")))
        assertFalse(formValid(fields, values + ("price_cents" to "x")))
        assertEquals("""{"name":"Hades","price_cents":950,"store":null,"hardware_id":3,"won":false}""", formBody(fields, values).toString())
    }

    @Test
    fun copyTags() {
        val sold = copyRules("sell_price_cents", mapOf("sell_price_cents" to "5"), inBundle = false)
        assertFalse(sold["sell_date"].isNullOrBlank())
        val backup = copyRules("backup", sold + mapOf("backup" to "true", "loaned" to "true", "format" to "physical"), inBundle = false)
        assertEquals("false", backup["loaned"])
        assertEquals("digital", backup["format"])
        assertEquals("", backup["sell_date"])
        // a copy from a bundle keeps the bundle's price
        assertNull(copyRules("won", mapOf("won" to "true"), inBundle = true)["buy_price_cents"])
    }
}
