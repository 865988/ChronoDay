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

    @Test
    fun `formatCommunityDetail combines town and POI or falls back cleanly`() {
        assertEquals(
            "西溪街道 · 西溪花园附近",
            DeviceLocationProvider.formatCommunityDetail(
                townRaw = "西溪街道",
                poiRaw = "西溪花园",
                streetRaw = "文三路",
                locationDescribeRaw = "在西溪花园附近",
                cityRaw = "杭州市",
                districtRaw = "西湖区"
            )
        )
        assertEquals(
            "西溪街道 · 文三路附近",
            DeviceLocationProvider.formatCommunityDetail(
                townRaw = "西溪街道",
                poiRaw = "",
                streetRaw = "文三路",
                locationDescribeRaw = "",
                cityRaw = "杭州市",
                districtRaw = "西湖区"
            )
        )
        assertEquals(
            "西溪湿地附近",
            DeviceLocationProvider.formatCommunityDetail(
                townRaw = "",
                poiRaw = "",
                streetRaw = "",
                locationDescribeRaw = "在西溪湿地附近",
                cityRaw = "杭州市",
                districtRaw = "西湖区"
            )
        )
    }

    @Test
    fun `gcj02ToWgs84 shifts mainland coordinates and preserves overseas coordinates`() {
        val (wgsLat, wgsLon) = DeviceLocationProvider.gcj02ToWgs84(30.2741, 120.1551)
        org.junit.Assert.assertTrue(kotlin.math.abs(wgsLat - 30.2741) > 0.0005)
        org.junit.Assert.assertTrue(kotlin.math.abs(wgsLon - 120.1551) > 0.0005)

        val (overseasLat, overseasLon) = DeviceLocationProvider.gcj02ToWgs84(35.6762, 139.6503)
        assertEquals(35.6762, overseasLat, 1e-6)
        assertEquals(139.6503, overseasLon, 1e-6)
    }
}
