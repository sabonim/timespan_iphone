package com.sabonim.timespan.platform.system

import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceModelTest {
    @Test
    fun `known code gets the name in front of it`() {
        assertEquals("iPhone 17 Pro (iPhone18,1)", deviceModelLabel("iPhone18,1"))
        assertEquals("iPhone Air (iPhone18,4)", deviceModelLabel("iPhone18,4"))
    }

    @Test
    fun `unknown code stays as it is`() {
        assertEquals("iPhone99,9", deviceModelLabel("iPhone99,9"))
        assertEquals("arm64", deviceModelLabel("arm64"))
        assertEquals("iPhone", deviceModelLabel("iPhone"))
    }
}
