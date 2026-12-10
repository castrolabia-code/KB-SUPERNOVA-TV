package com.castrolabs.kbsupernova.core.data

import com.castrolabs.kbsupernova.core.data.epg.XmltvParser
import com.castrolabs.kbsupernova.core.model.Programme
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class XmltvParserTest {
    private val xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="A24.ar"><display-name>A24</display-name></channel>
          <programme start="20261209200000 +0000" stop="20261209210000 +0000" channel="A24.ar">
            <title lang="es">Noticiero Central</title><desc>Resumen del día</desc>
          </programme>
          <programme start="20261209210000 +0000" stop="20261209220000 +0000" channel="A24.ar@SD">
            <title>Debate</title>
          </programme>
          <programme start="20261209200000 +0000" stop="20261209210000 +0000" channel="Other.us">
            <title>No deseado</title>
          </programme>
          <programme start="20261201200000 +0000" stop="20261201210000 +0000" channel="A24.ar">
            <title>Viejo</title>
          </programme>
        </tv>
    """.trimIndent()

    @Test
    fun parsesOnlyWantedChannelsInsideWindow() {
        val out = ArrayList<Programme>()
        val start = XmltvParser.parseTime("20261209000000 +0000")!!
        val end = XmltvParser.parseTime("20261210000000 +0000")!!
        val n = XmltvParser().parse(xml.byteInputStream(), setOf("a24.ar"), start, end) { out += it }
        assertThat(n).isEqualTo(2)
        assertThat(out.map { it.title }).containsExactly("Noticiero Central", "Debate").inOrder()
        assertThat(out[0].description).isEqualTo("Resumen del día")
        assertThat(out[0].endMillis - out[0].startMillis).isEqualTo(3_600_000)
    }

    @Test
    fun parsesTimezones() {
        val utc = XmltvParser.parseTime("20261209200000 +0000")!!
        val ar = XmltvParser.parseTime("20261209170000 -0300")!!
        assertThat(ar).isEqualTo(utc)
        assertThat(XmltvParser.parseTime("20261209200000")).isEqualTo(utc)
        assertThat(XmltvParser.parseTime("basura")).isNull()
    }

    @Test
    fun programmeProgress() {
        val p = Programme("x", "t", 1_000, 2_000)
        assertThat(p.progress(1_500)).isWithin(0.001f).of(0.5f)
        assertThat(p.isAiring(2_000)).isFalse()
    }
}
