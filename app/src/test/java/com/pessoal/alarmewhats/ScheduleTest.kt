package com.pessoal.alarmewhats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/** Quem pode tocar em cada horário, principalmente nas janelas que passam da meia-noite. */
class ScheduleTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    @Before
    fun fuso() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    // 25/12/2026 é sexta-feira.
    private fun t(d: Int, h: Int, m: Int = 0, mes: Int = 12) =
        LocalDateTime.of(2026, mes, d, h, m).atZone(zone).toInstant().toEpochMilli()

    private val noite = Rule(name = "João", mode = Mode.RECURRING, startMin = 22 * 60, endMin = 7 * 60, days = (1..5).toSet())
    private val livre = Settings()

    @Test
    fun recorrenteQuePassaDaMeiaNoite() {
        assertTrue("sex 23:00", Schedule.isActive(noite, t(25, 23)))
        assertTrue("sáb 06:59: janela começou na sexta", Schedule.isActive(noite, t(26, 6, 59)))
        assertFalse("sáb 07:00: fim é exclusivo", Schedule.isActive(noite, t(26, 7)))
        assertFalse("sáb 23:00: sábado não está nos dias", Schedule.isActive(noite, t(26, 23)))
        assertFalse("seg 06:00: veio de domingo, que não está nos dias", Schedule.isActive(noite, t(28, 6)))
        assertTrue("seg 22:00", Schedule.isActive(noite, t(28, 22)))
        assertFalse("seg 21:59", Schedule.isActive(noite, t(28, 21, 59)))
    }

    @Test
    fun inicioIgualAoFimValeVinteQuatroHoras() {
        val r = noite.copy(startMin = 8 * 60, endMin = 8 * 60, days = setOf(5)) // sexta 08:00 até sábado 08:00
        assertTrue(Schedule.isActive(r, t(25, 8)))
        assertTrue(Schedule.isActive(r, t(26, 7, 59)))
        assertFalse(Schedule.isActive(r, t(26, 8)))
    }

    @Test
    fun umaVezQuePassaDaMeiaNoite() {
        val r = Rule(name = "Carla", mode = Mode.ONCE, startMin = 23 * 60, endMin = 2 * 60,
            onceDay = LocalDate.of(2026, 12, 26).toEpochDay())
        assertFalse(Schedule.isActive(r, t(25, 23, 30)))
        assertTrue(Schedule.isActive(r, t(26, 23, 30)))
        assertTrue(Schedule.isActive(r, t(27, 1, 59)))
        assertFalse(Schedule.isActive(r, t(27, 2)))
        assertTrue("acabou: some da lista", Schedule.isExpired(r, t(27, 2)))
        assertFalse(Schedule.isExpired(r, t(26, 12)))
    }

    @Test
    fun silencioEPausaRespeitamOHorario() {
        val silenciado = noite.copy(silencedUntil = t(26, 7))
        assertFalse(Schedule.canRing(silenciado, t(25, 23), livre))
        assertTrue("volta na próxima janela", Schedule.canRing(silenciado, t(28, 22), livre))
        val pausa = livre.copy(pausedUntil = t(26, 1))
        assertFalse(Schedule.canRing(noite, t(25, 23), pausa))
        assertTrue(Schedule.canRing(noite, t(26, 1), pausa))
        assertFalse(Schedule.canRing(noite.copy(enabled = false), t(25, 23), livre))
        assertFalse(Schedule.canRing(noite, t(25, 23), livre.copy(enabled = false)))
    }

    @Test
    fun silenciarAteAProximaJanela() {
        val ate = Schedule.silenceUntil(noite, t(25, 23))!!
        assertEquals(t(26, 7), ate)
        assertEquals(t(28, 22), Schedule.nextStart(noite, ate)!!.toInstant().toEpochMilli())
    }

    @Test
    fun faixasNoiteEDia() {
        assertEquals("23:40 é da noite que começou às 20:00", t(25, 20), Schedule.bandStart(t(25, 23, 40), night = true))
        assertEquals("03:00 é da noite que começou ontem", t(25, 20), Schedule.bandStart(t(26, 3), night = true))
        assertEquals("14:00 pedindo Noite mostra a próxima", t(25, 20), Schedule.bandStart(t(25, 14), night = true))
        assertEquals(t(25, 8), Schedule.bandStart(t(25, 14), night = false))
        assertEquals("23:00 pedindo Dia mostra amanhã", t(26, 8), Schedule.bandStart(t(25, 23), night = false))
        assertTrue(Schedule.isNight(t(26, 3)))
        assertFalse(Schedule.isNight(t(26, 8)))
    }

    @Test
    fun barrasDaLinhaDoTempo() {
        val de = t(25, 20)
        val ate = de + 12 * 3_600_000L
        assertEquals(listOf(t(25, 22) to t(26, 7)), Schedule.windows(noite, de, ate))
        assertEquals("sábado à noite não tem janela", emptyList<Pair<Long, Long>>(), Schedule.windows(noite, t(26, 20), t(27, 8)))
        assertEquals(listOf(de to ate), Schedule.windows(Rule(name = "Mãe"), de, ate))
    }

    @Test
    fun frases() {
        assertEquals("Ninguém pode te acordar.", Schedule.sentence(emptyList()))
        assertEquals("Só Mãe pode te acordar.", Schedule.sentence(listOf("Mãe")))
        assertEquals("Mãe e Bruno podem te acordar.", Schedule.sentence(listOf("Mãe", "Bruno")))
        assertEquals("A, B e C podem te acordar.", Schedule.sentence(listOf("A", "B", "C")))
        assertEquals("A, B e mais 2 podem te acordar.", Schedule.sentence(listOf("A", "B", "C", "D")))
    }

    @Test
    fun textoDaLinha() {
        val agora = t(25, 12)
        assertEquals("22:00 às 07:00, seg a sex, se insistir", Schedule.rowText(noite.copy(insist = true), agora))
        assertEquals("Sempre", Schedule.rowText(Rule(name = "Mãe"), agora))
        val umaVez = Rule(name = "C", mode = Mode.ONCE, startMin = 23 * 60, endMin = 2 * 60, onceDay = LocalDate.of(2026, 12, 26).toEpochDay())
        assertEquals("Só amanhã, 23:00 às 02:00", Schedule.rowText(umaVez, agora))
        assertEquals("Seg, 28/12, 23:00 às 02:00", Schedule.rowText(umaVez.copy(onceDay = LocalDate.of(2026, 12, 28).toEpochDay()), agora))
        assertEquals("Desligado", Schedule.rowText(noite.copy(enabled = false), agora))
    }
}
