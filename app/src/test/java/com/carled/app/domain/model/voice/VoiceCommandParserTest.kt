package com.carled.app.domain.model.voice

import com.carled.app.domain.model.CustomerOwnedCharacterResponse
import com.carled.app.domain.model.TextProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {

    private val sampleCharacters = listOf(
        CustomerOwnedCharacterResponse(1L, "Heo Hồng Cổ Điển", "https://cdn/1.gif", 1, 200),
        CustomerOwnedCharacterResponse(2L, "Capybara Ôm Táo Đỏ", "https://cdn/2.gif", 4, 150),
        CustomerOwnedCharacterResponse(4L, "Cô Nàng Tinh Nghịch", "https://cdn/4.gif", 6, 120),
        CustomerOwnedCharacterResponse(5L, "Nezuko (Thanh Gươm Diệt Quỷ)", "https://cdn/5.gif", 8, 120),
        CustomerOwnedCharacterResponse(10L, "Sakura Miku Hoa Anh Đào", "https://cdn/10.gif", 6, 150)
    )

    private val sampleProfiles = listOf(
        TextProfile("1", "Chào buổi sáng", "GOOD MORNING", 1, 50, "scroll_left", 255, 255, 255),
        TextProfile("2", "Xin đường", "XIN DUONG", 1, 60, "scroll_left", 255, 120, 0),
        TextProfile("3", "Cảm ơn", "THANK YOU", 1, 50, "static", 0, 255, 100)
    )

    // --- Open Screen commands (navigate only, do NOT push to LED) ---

    @Test
    fun parse_openGalleryScreen() {
        val cmd1 = VoiceCommandParser.parse("Mở kho ảnh")
        assertTrue(cmd1 is VoiceCommand.OpenGalleryScreen)

        val cmd2 = VoiceCommandParser.parse("Vào thư viện")
        assertTrue(cmd2 is VoiceCommand.OpenGalleryScreen)
    }

    @Test
    fun parse_openTextProfilesScreen() {
        val cmd = VoiceCommandParser.parse("Mở profile")
        assertTrue(cmd is VoiceCommand.OpenTextProfilesScreen)
        val openCmd = cmd as VoiceCommand.OpenTextProfilesScreen
        assertNull(openCmd.selectedIndex)
        assertNull(openCmd.selectedQuery)
    }

    @Test
    fun parse_openTextProfilesScreenWithSelectedIndex() {
        val cmd = VoiceCommandParser.parse("Mở profile chữ số 3")
        assertTrue(cmd is VoiceCommand.OpenTextProfilesScreen)
        assertEquals(3, (cmd as VoiceCommand.OpenTextProfilesScreen).selectedIndex)
    }

    @Test
    fun parse_openCharacterScreenWithoutProjecting() {
        val cmd = VoiceCommandParser.parse("Mở hình Cô nàng tinh nghịch")
        assertTrue(cmd is VoiceCommand.OpenCharacterScreen)
        val matched = VoiceCommandParser.findBestCharacter(
            (cmd as VoiceCommand.OpenCharacterScreen).query,
            sampleCharacters
        )
        assertNotNull(matched)
        assertEquals("Cô Nàng Tinh Nghịch", matched?.item?.characterName)
    }

    @Test
    fun parse_openControlAndHomeScreens() {
        assertTrue(VoiceCommandParser.parse("Mở trang chủ") is VoiceCommand.OpenHomeScreen)
        assertTrue(VoiceCommandParser.parse("Mở màn hình chính") is VoiceCommand.OpenHomeScreen)
        assertTrue(VoiceCommandParser.parse("Mở trang kho ảnh") is VoiceCommand.OpenGalleryScreen)
        assertTrue(VoiceCommandParser.parse("Vào thiết bị") is VoiceCommand.OpenControlScreen)
        assertTrue(VoiceCommandParser.parse("Mở tải ảnh") is VoiceCommand.OpenPhotoUploadScreen)
        assertTrue(VoiceCommandParser.parse("Mở chiếu ảnh") is VoiceCommand.OpenPhotoUploadScreen)
        assertTrue(VoiceCommandParser.parse("Mở studio") is VoiceCommand.OpenStudioScreen)
        assertTrue(VoiceCommandParser.parse("Mở thiết kế") is VoiceCommand.OpenStudioScreen)
        assertTrue(VoiceCommandParser.parse("Mở đơn sắc") is VoiceCommand.OpenEffectScreen)
        assertTrue(VoiceCommandParser.parse("Mở tín hiệu xe") is VoiceCommand.OpenVehicleSlotsScreen)
        assertTrue(VoiceCommandParser.parse("Mở cuộn ảnh") is VoiceCommand.OpenImageReelsScreen)
        assertTrue(VoiceCommandParser.parse("Mở đặt vẽ") is VoiceCommand.OpenCommissionScreen)
        assertTrue(VoiceCommandParser.parse("Mở hồ sơ") is VoiceCommand.OpenAccountScreen)
    }

    @Test
    fun parse_openAndProjectImageReelByIndexAndName() {
        assertTrue(VoiceCommandParser.parse("Mở cuộn ảnh") is VoiceCommand.OpenImageReelsScreen)
        assertTrue(VoiceCommandParser.parse("Mở danh sách cuộn ảnh") is VoiceCommand.OpenImageReelsScreen)
        assertTrue(VoiceCommandParser.parse("Mở cuộn ảnh số 1") is VoiceCommand.OpenImageReelsScreen)
        assertTrue(VoiceCommandParser.parse("Xem cuộn ảnh đi chơi") is VoiceCommand.OpenImageReelsScreen)

        val byIndex = VoiceCommandParser.parse("Chiếu cuộn ảnh số 2")
        assertTrue(byIndex is VoiceCommand.ProjectImageReelByIndex)
        assertEquals(2, (byIndex as VoiceCommand.ProjectImageReelByIndex).index)

        val bySpoken = VoiceCommandParser.parse("Phát cuộn ảnh số ba")
        assertTrue(bySpoken is VoiceCommand.ProjectImageReelByIndex)
        assertEquals(3, (bySpoken as VoiceCommand.ProjectImageReelByIndex).index)

        val byOpenToLed = VoiceCommandParser.parse("Mở cuộn ảnh 1 lên LED")
        assertTrue(byOpenToLed is VoiceCommand.ProjectImageReelByIndex)
        assertEquals(1, (byOpenToLed as VoiceCommand.ProjectImageReelByIndex).index)

        val byQuery = VoiceCommandParser.parse("Chiếu cuộn đi chơi")
        assertTrue(byQuery is VoiceCommand.ProjectImageReelByQuery)
        assertEquals("di choi", (byQuery as VoiceCommand.ProjectImageReelByQuery).query)

        val byQueryWithYear = VoiceCommandParser.parse("Chiếu cuộn ảnh Tết 2026")
        assertTrue(byQueryWithYear is VoiceCommand.ProjectImageReelByQuery)
        assertEquals("tet 2026", (byQueryWithYear as VoiceCommand.ProjectImageReelByQuery).query)
    }

    @Test
    fun parse_projectTextProfileWithDurationSecondsAndMinutes() {
        val byIndexSec = VoiceCommandParser.parse("Chiếu mẫu chữ số 1 trong 15 giây")
        assertTrue(byIndexSec is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(1, (byIndexSec as VoiceCommand.ProjectTextProfileByIndex).index)
        assertEquals(15, byIndexSec.durationSeconds)

        val byIndexAfterLed = VoiceCommandParser.parse("Chiếu mẫu chữ số 2 lên LED trong 20 giây")
        assertTrue(byIndexAfterLed is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(2, (byIndexAfterLed as VoiceCommand.ProjectTextProfileByIndex).index)
        assertEquals(20, byIndexAfterLed.durationSeconds)

        val byOpenToLedWithSec = VoiceCommandParser.parse("Mở mẫu chữ số 3 lên LED trong 10 giây")
        assertTrue(byOpenToLedWithSec is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(3, (byOpenToLedWithSec as VoiceCommand.ProjectTextProfileByIndex).index)
        assertEquals(10, byOpenToLedWithSec.durationSeconds)

        val byQuerySec = VoiceCommandParser.parse("Chiếu mẫu chữ xin đường trong 30 giây")
        assertTrue(byQuerySec is VoiceCommand.ProjectTextProfileByQuery)
        assertEquals("xin duong", (byQuerySec as VoiceCommand.ProjectTextProfileByQuery).query)
        assertEquals(30, byQuerySec.durationSeconds)

        val bySpokenSec = VoiceCommandParser.parse("Chiếu mẫu chữ cảm ơn mười lăm giây")
        assertTrue(bySpokenSec is VoiceCommand.ProjectTextProfileByQuery)
        assertEquals("cam on", (bySpokenSec as VoiceCommand.ProjectTextProfileByQuery).query)
        assertEquals(15, bySpokenSec.durationSeconds)

        val byMinute = VoiceCommandParser.parse("Chiếu mẫu chữ số 1 trong 1 phút")
        assertTrue(byMinute is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(1, (byMinute as VoiceCommand.ProjectTextProfileByIndex).index)
        assertEquals(60, byMinute.durationSeconds)

        val byHalfMinute = VoiceCommandParser.parse("Chiếu mẫu chữ số 2 nửa phút")
        assertTrue(byHalfMinute is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(2, (byHalfMinute as VoiceCommand.ProjectTextProfileByIndex).index)
        assertEquals(30, byHalfMinute.durationSeconds)

        val unlimited = VoiceCommandParser.parse("Chiếu mẫu chữ số 1 không giới hạn")
        assertTrue(unlimited is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(1, (unlimited as VoiceCommand.ProjectTextProfileByIndex).index)
        assertNull(unlimited.durationSeconds)
    }

    // --- Project to LED commands ---

    @Test
    fun parse_projectTextProfileByDigitIndex() {
        val cmd = VoiceCommandParser.parse("Chiếu Profile Text số 3")
        assertTrue(cmd is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(3, (cmd as VoiceCommand.ProjectTextProfileByIndex).index)
    }

    @Test
    fun parse_projectTextProfileWhenOpenVerbHasExplicitLedTarget() {
        val cmd = VoiceCommandParser.parse("OK GOOGLE Mở Profile số 3 lên LED")
        assertTrue(cmd is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(3, (cmd as VoiceCommand.ProjectTextProfileByIndex).index)
    }

    @Test
    fun parse_projectTextProfileByVietnameseSpokenNumber() {
        val cmd = VoiceCommandParser.parse("Đổi sang profile chữ số ba lên bảng LED")
        assertTrue(cmd is VoiceCommand.ProjectTextProfileByIndex)
        assertEquals(3, (cmd as VoiceCommand.ProjectTextProfileByIndex).index)
    }

    @Test
    fun parse_projectTextProfileByName() {
        val cmd = VoiceCommandParser.parse("Chiếu profile xin đường")
        assertTrue(cmd is VoiceCommand.ProjectTextProfileByQuery)
        val matched = VoiceCommandParser.findBestTextProfile(
            (cmd as VoiceCommand.ProjectTextProfileByQuery).query,
            sampleProfiles
        )
        assertNotNull(matched)
        assertEquals("2", matched?.item?.id)
    }

    @Test
    fun parse_projectGalleryCharacterWithSpeechMisrecognition() {
        val cmd = VoiceCommandParser.parse("Chiếu hình Cô bé tinh dịch lên")
        assertTrue(cmd is VoiceCommand.ProjectGalleryCharacter)
        val matched = VoiceCommandParser.findBestCharacter(
            (cmd as VoiceCommand.ProjectGalleryCharacter).query,
            sampleCharacters
        )
        assertNotNull(matched)
        assertEquals("Cô Nàng Tinh Nghịch", matched?.item?.characterName)
    }

    @Test
    fun parse_projectGalleryCharacterByPartialName() {
        val cmd = VoiceCommandParser.parse("Chiếu ảnh Capybara lên LED")
        assertTrue(cmd is VoiceCommand.ProjectGalleryCharacter)
        val matched = VoiceCommandParser.findBestCharacter(
            (cmd as VoiceCommand.ProjectGalleryCharacter).query,
            sampleCharacters
        )
        assertNotNull(matched)
        assertEquals("Capybara Ôm Táo Đỏ", matched?.item?.characterName)
    }

    @Test
    fun parse_unrelatedGibberishReturnsNoMatch() {
        val matched = VoiceCommandParser.findBestCharacter("xyz qwert 999", sampleCharacters)
        assertNull(matched)
    }

    // --- Invalid / unsupported commands must return null (never guess) ---

    @Test
    fun parse_invalidCommandsWithoutKeywordReturnNull() {
        assertNull(VoiceCommandParser.parse("Hôm nay trời đẹp quá"))
        assertNull(VoiceCommandParser.parse("Capybara"))
        assertNull(VoiceCommandParser.parse("Profile số 3"))
        assertNull(VoiceCommandParser.parse("Kho ảnh"))
        assertNull(VoiceCommandParser.parse("Alo 1 2 3"))
    }

    @Test
    fun parse_invalidTargetAfterKeywordReturnsNull() {
        assertNull(VoiceCommandParser.parse("Mở facebook"))
        assertNull(VoiceCommandParser.parse("Mở nhạc đi"))
        assertNull(VoiceCommandParser.parse("Chiếu cái gì đó bậy bạ"))
        assertNull(VoiceCommandParser.parse("Chiếu ảnh"))
        assertNull(VoiceCommandParser.parse("Chiếu profile"))
        assertNull(VoiceCommandParser.parse("Độ sáng bậy bạ"))
    }

    // --- Direct LED Hardware Control commands ---

    @Test
    fun parse_ledPowerOnAndOff() {
        val off = VoiceCommandParser.parse("Tắt LED")
        assertTrue(off is VoiceCommand.SetLedPower)
        assertEquals(false, (off as VoiceCommand.SetLedPower).on)

        val on = VoiceCommandParser.parse("Bật đèn LED")
        assertTrue(on is VoiceCommand.SetLedPower)
        assertEquals(true, (on as VoiceCommand.SetLedPower).on)
    }

    @Test
    fun parse_ledBrightnessPercentAndRelative() {
        val fifty = VoiceCommandParser.parse("Độ sáng 50%")
        assertTrue(fifty is VoiceCommand.SetLedBrightnessPercent)
        assertEquals(50, (fifty as VoiceCommand.SetLedBrightnessPercent).percent)

        val max = VoiceCommandParser.parse("Độ sáng tối đa")
        assertTrue(max is VoiceCommand.SetLedBrightnessPercent)
        assertEquals(100, (max as VoiceCommand.SetLedBrightnessPercent).percent)

        val spoken = VoiceCommandParser.parse("Chỉnh độ sáng tám mươi phần trăm")
        assertTrue(spoken is VoiceCommand.SetLedBrightnessPercent)
        assertEquals(80, (spoken as VoiceCommand.SetLedBrightnessPercent).percent)

        val up = VoiceCommandParser.parse("Tăng độ sáng")
        assertTrue(up is VoiceCommand.AdjustLedBrightness)
        assertTrue((up as VoiceCommand.AdjustLedBrightness).deltaPercent > 0)

        val down = VoiceCommandParser.parse("Giảm độ sáng LED")
        assertTrue(down is VoiceCommand.AdjustLedBrightness)
        assertTrue((down as VoiceCommand.AdjustLedBrightness).deltaPercent < 0)
    }

    @Test
    fun parse_clearLedScreen() {
        assertTrue(VoiceCommandParser.parse("Xóa màn hình") is VoiceCommand.ClearLedScreen)
        assertTrue(VoiceCommandParser.parse("Xóa bảng LED") is VoiceCommand.ClearLedScreen)
    }
}
