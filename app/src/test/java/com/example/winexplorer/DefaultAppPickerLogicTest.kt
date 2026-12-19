package com.example.winexplorer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultAppPickerLogicTest {

    @Test
    fun preselectsDefaultForFirstOpenWithoutExistingDefault() {
        assertTrue(
            DefaultAppPickerLogic.shouldPreselectDefault(
                isDefaultPickerMode = false,
                currentDefaultLabel = null
            )
        )
    }

    @Test
    fun doesNotPreselectWhenDefaultExistsOrInDefaultPickerMode() {
        // 通过「打开方式…」再次打开且已有默认：默认不勾选，避免误改默认应用
        assertFalse(
            DefaultAppPickerLogic.shouldPreselectDefault(
                isDefaultPickerMode = false,
                currentDefaultLabel = "WPS Office"
            )
        )
        // 「选择默认打开方式」模式：复选框不展示
        assertFalse(
            DefaultAppPickerLogic.shouldPreselectDefault(
                isDefaultPickerMode = true,
                currentDefaultLabel = null
            )
        )
        assertFalse(
            DefaultAppPickerLogic.shouldPreselectDefault(
                isDefaultPickerMode = true,
                currentDefaultLabel = "WPS Office"
            )
        )
    }
}
