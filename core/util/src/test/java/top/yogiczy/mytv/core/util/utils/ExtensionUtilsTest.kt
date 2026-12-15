package top.yogiczy.mytv.core.util.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionUtilsTest {
    @Test fun semVerComparisonOrdersStableAndMultiDigitCiBuildsCorrectly() {
        val ordered = listOf(
            "1.4.0",
            "1.4.1-ci.1.aaaaaaa",
            "1.4.1-ci.2.bbbbbbb",
            "1.4.1-ci.10.ccccccc",
            "1.4.1-ci.120.ddddddd",
            "1.4.1",
            "1.5.0-ci.1.eeeeeee",
            "1.5.0",
        )
        for (i in 0 until ordered.lastIndex) {
            for (j in i + 1 until ordered.size) {
                assertTrue("${ordered[i]} < ${ordered[j]}", ordered[i].compareVersion(ordered[j]) < 0)
                assertTrue("${ordered[j]} > ${ordered[i]}", ordered[j].compareVersion(ordered[i]) > 0)
            }
        }
        assertEquals(0, "v1.4.1-ci.3.20398f9".compareVersion("1.4.1-ci.3.20398f9+build1"))
        assertEquals(0, "V1.4.0".compareVersion("1.4.0"))
    }
}
