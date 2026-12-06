package com.chronoday.app.data.location

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceLocationProviderTest {

    @Test
    fun `toSimplifiedChinese converts common traditional city names`() {
        assertEquals("绍兴", DeviceLocationProvider.toSimplifiedChinese("紹興"))
        assertEquals("广州", DeviceLocationProvider.toSimplifiedChinese("廣州"))
        assertEquals("厦门", DeviceLocationProvider.toSimplifiedChinese("廈門"))
        assertEquals("杭州西湖区", DeviceLocationProvider.toSimplifiedChinese("杭州西湖區"))
        assertEquals("杭州余杭区", DeviceLocationProvider.toSimplifiedChinese("杭州餘杭區"))
    }

    @Test
    fun `formatCityDistrict produces city dot district format`() {
        assertEquals("杭州·西湖", DeviceLocationProvider.formatCityDistrict("杭州市", "西湖区"))
        assertEquals("杭州·萧山", DeviceLocationProvider.formatCityDistrict("杭州市", "蕭山區"))
        assertEquals("绍兴·越城", DeviceLocationProvider.formatCityDistrict("紹興市", "越城區"))
        assertEquals("杭州", DeviceLocationProvider.formatCityDistrict("杭州市", "杭州市"))
        assertEquals("北京", DeviceLocationProvider.formatCityDistrict("北京市", ""))
    }

    @Test
    fun `formatLocationDetail formats road or landmark cleanly`() {
        assertEquals("文三路附近", DeviceLocationProvider.formatLocationDetail("文三路", "123", "杭州市", "西湖区"))
        assertEquals("西溪湿地附近", DeviceLocationProvider.formatLocationDetail("", "西溪湿地", "杭州市", "西湖区"))
        assertEquals("", DeviceLocationProvider.formatLocationDetail("", "10086", "杭州市", "西湖区"))
        assertEquals("", DeviceLocationProvider.formatLocationDetail("", "西湖区", "杭州市", "西湖区"))
    }
}
