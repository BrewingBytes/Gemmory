package com.brewingbytes.gemmory.policy

import com.brewingbytes.gemmory.save.ByteWriter
import com.brewingbytes.gemmory.save.Decoded
import com.brewingbytes.gemmory.save.Envelope
import com.brewingbytes.gemmory.save.Refusal
import com.brewingbytes.gemmory.save.hex
import com.brewingbytes.gemmory.save.i64
import com.brewingbytes.gemmory.save.toHex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FirstRunCodecTest {
    @Test
    fun roundTripsEveryField() {
        val states = listOf(
            FirstRunState(firstLaunchMillis = 0),
            FirstRunState(firstLaunchMillis = 1_765_000_000_000, launchLogged = true, gemLogged = true),
            FirstRunState(
                firstLaunchMillis = Long.MAX_VALUE,
                referrerRead = true,
                referrerRaw = "utm_source=share&utm_content=starter·é",
                sharedId = "starter",
                sharedDay = 20_436,
                landingEnded = true,
                whereFound = WhereFound.SKIPPED,
                whereFoundSeed = Long.MIN_VALUE,
            ),
            FirstRunState(firstLaunchMillis = -1, referrerRaw = "", whereFound = WhereFound.DECIDED, whereFoundSeed = 42),
        ) + WhereFound.entries.map { FirstRunState(firstLaunchMillis = 5, whereFound = it) }
        for (s in states) assertEquals(s, assertIs<Decoded.Ok<FirstRunState>>(FirstRunCodec.decode(FirstRunCodec.encode(s))).value)
        assertEquals("GMRF", FirstRunCodec.encode(FirstRunState(0)).copyOf(4).decodeToString())
    }

    /**
     * The v1 bytes, pinned: files already on phones are read with this layout and never migrated, so a reordered field
     * or a renumbered answer state fails here, not as a wrong state on a player's phone.
     */
    @Test
    fun pinsTheV1Bytes() {
        val state = FirstRunState(
            firstLaunchMillis = 0x0102030405060708,
            launchLogged = true,
            gemLogged = true,
            referrerRead = true,
            referrerRaw = "r=1",
            sharedId = "s",
            sharedDay = 0x1112131415161718,
            landingEnded = true,
            whereFound = WhereFound.SHOWN,
            whereFoundSeed = -2,
        )
        val goldenV1 = "474d524600013f01020304050607080003723d31000173111213141516171803fffffffffffffffe230ee619"
        assertEquals(goldenV1, FirstRunCodec.encode(state).toHex())
        assertEquals(state, assertIs<Decoded.Ok<FirstRunState>>(FirstRunCodec.decode(hex(goldenV1))).value)
    }

    @Test
    fun refusesDamagedForeignAndNewerFiles() {
        val bytes = FirstRunCodec.encode(FirstRunState(7, launchLogged = true, whereFound = WhereFound.SHOWN))
        val flipped = bytes.copyOf().also { it[8] = (it[8].toInt() xor 1).toByte() }
        assertEquals(Decoded.Refused(Refusal.BadCrc), FirstRunCodec.decode(flipped))
        assertEquals(Decoded.Refused(Refusal.TooShort), FirstRunCodec.decode(bytes.copyOf(5)))
        assertEquals(Decoded.Refused(Refusal.BadMagic), FirstRunCodec.decode(EntitlementCodec.encode(EntitlementRecord())))
        val body = bytes.copyOfRange(Envelope.HEADER_SIZE, bytes.size - Envelope.TRAILER_SIZE)
        assertEquals(Decoded.Refused(Refusal.NewerVersion(2)), FirstRunCodec.decode(Envelope.wrap(FirstRunCodec.MAGIC, 2, body)))
        assertEquals(Decoded.Refused(Refusal.NoMigration(0)), FirstRunCodec.decode(Envelope.wrap(FirstRunCodec.MAGIC, 0, body)))
    }

    @Test
    fun refusesImpossibleValues() {
        fun body(flags: Int, whereFound: Int, extra: Int? = null, string: Int? = null): ByteArray {
            val w = ByteWriter()
            w.u8(flags)
            w.i64(1)
            string?.let { w.u16(it) }
            w.i64(0)
            w.u8(whereFound)
            w.i64(0)
            extra?.let(w::u8)
            return Envelope.wrap(FirstRunCodec.MAGIC, FirstRunCodec.VERSION, w.toByteArray())
        }
        assertIs<Decoded.Ok<FirstRunState>>(FirstRunCodec.decode(body(15, WhereFound.entries.size)))
        for ((name, bytes) in listOf(
            "unknown flag" to body(64, 0),
            "unknown answer state" to body(0, WhereFound.entries.size + 1),
            "trailing byte" to body(0, 0, extra = 1),
            "string past the end" to body(16, 0, string = 500),
        )) {
            assertEquals(Decoded.Refused(Refusal.Malformed), FirstRunCodec.decode(bytes), name)
        }
    }
}
