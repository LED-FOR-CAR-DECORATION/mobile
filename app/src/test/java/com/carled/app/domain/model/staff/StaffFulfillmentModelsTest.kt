package com.carled.app.domain.model.staff

import com.carled.app.domain.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffFulfillmentModelsTest {

    @Test
    fun extractSerialNumberFromQr_extractsFromSignedFactoryJson() {
        val raw = """{"v":1,"sn":"LMT-64X32-SEED-0003","mac":"AA:BB:CC:11:22:03","sig":"7f8c1234"}"""
        assertEquals("LMT-64X32-SEED-0003", extractSerialNumberFromQr(raw))
    }

    @Test
    fun extractSerialNumberFromQr_extractsFromWrappedQrPayloadJson() {
        val raw = """{"qrPayload":"{\"v\":1,\"sn\":\"LMT-64X64-SEED-0001\",\"mac\":\"AA:BB:CC:11:22:01\",\"sig\":\"abc\"}"}"""
        assertEquals("LMT-64X64-SEED-0001", extractSerialNumberFromQr(raw))
    }

    @Test
    fun extractSerialNumberFromQr_acceptsPlainSerial() {
        assertEquals("LMT-64X64-M1-0005", extractSerialNumberFromQr("  LMT-64X64-M1-0005  "))
    }

    @Test
    fun extractSerialNumberFromQr_rejectsUrlAndUnrelatedJson() {
        assertNull(extractSerialNumberFromQr("https://lumintra.shop/products/1"))
        assertNull(extractSerialNumberFromQr("""{"foo":"bar"}"""))
        assertNull(extractSerialNumberFromQr("   "))
    }

    @Test
    fun userIsStaffFulfillmentRole_matchesInternalRolesOnly() {
        assertTrue(User("1", "staff@lumintra.com", "Nhân viên", "STAFF").isStaffFulfillmentRole)
        assertTrue(User("2", "manager@lumintra.com", "Quản lý", "ROLE_MANAGER").isStaffFulfillmentRole)
        assertTrue(User("3", "admin@lumintra.com", "Admin", "ADMIN").isStaffFulfillmentRole)
        assertFalse(User("4", "customer@lumintra.com", "Customer", "CUSTOMER").isStaffFulfillmentRole)
        assertFalse(User("5", "designer@lumintra.com", "Designer", "DESIGNER").isStaffFulfillmentRole)
    }
}
