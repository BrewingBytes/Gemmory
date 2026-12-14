package com.brewingbytes.gemmory.policy

import com.brewingbytes.gemmory.save.ByteReader
import com.brewingbytes.gemmory.save.ByteWriter
import com.brewingbytes.gemmory.save.Decoded
import com.brewingbytes.gemmory.save.Envelope
import com.brewingbytes.gemmory.save.MalformedException
import com.brewingbytes.gemmory.save.Refusal
import com.brewingbytes.gemmory.save.i64

/**
 * [FirstRunState] as a file, "GMRF" (iOS Stage 2, T65): on iOS the launch funnel can't be a defaults suite, since a
 * suite is always backed up, so it's a file in a folder kept out of backup. Android keeps its `first_run`
 * SharedPreferences (never migrated, eng D7). Every field is kept, so the file carries the whole state.
 */
object FirstRunCodec {
    val MAGIC = "GMRF".encodeToByteArray()
    const val VERSION = 1

    private const val LAUNCH_LOGGED = 1
    private const val GEM_LOGGED = 2
    private const val REFERRER_READ = 4
    private const val LANDING_ENDED = 8
    private const val HAS_REFERRER = 16
    private const val HAS_SHARED_ID = 32
    private const val FLAGS = 63

    fun encode(state: FirstRunState): ByteArray {
        val w = ByteWriter()
        var flags = 0
        if (state.launchLogged) flags = flags or LAUNCH_LOGGED
        if (state.gemLogged) flags = flags or GEM_LOGGED
        if (state.referrerRead) flags = flags or REFERRER_READ
        if (state.landingEnded) flags = flags or LANDING_ENDED
        if (state.referrerRaw != null) flags = flags or HAS_REFERRER
        if (state.sharedId != null) flags = flags or HAS_SHARED_ID
        w.u8(flags)
        w.i64(state.firstLaunchMillis)
        state.referrerRaw?.let { w.string(it) }
        state.sharedId?.let { w.string(it) }
        w.i64(state.sharedDay)
        w.u8(state.whereFound?.let { it.ordinal + 1 } ?: 0)
        w.i64(state.whereFoundSeed)
        return Envelope.wrap(MAGIC, VERSION, w.toByteArray())
    }

    fun decode(bytes: ByteArray): Decoded<FirstRunState> {
        val opened = when (val o = Envelope.open(bytes, MAGIC)) {
            is Decoded.Refused -> return o
            is Decoded.Ok -> o.value
        }
        if (opened.version > VERSION) return Decoded.Refused(Refusal.NewerVersion(opened.version))
        if (opened.version < VERSION) return Decoded.Refused(Refusal.NoMigration(opened.version))
        val state = try {
            val r = ByteReader(opened.body)
            val flags = r.u8()
            if (flags and FLAGS.inv() != 0) throw MalformedException()
            val firstLaunch = r.i64()
            val referrer = if (flags and HAS_REFERRER != 0) r.string() else null
            val sharedId = if (flags and HAS_SHARED_ID != 0) r.string() else null
            val sharedDay = r.i64()
            val whereFound = r.u8()
            val seed = r.i64()
            if (r.remaining != 0 || whereFound > WhereFound.entries.size) throw MalformedException()
            FirstRunState(
                firstLaunchMillis = firstLaunch,
                launchLogged = flags and LAUNCH_LOGGED != 0,
                gemLogged = flags and GEM_LOGGED != 0,
                referrerRead = flags and REFERRER_READ != 0,
                referrerRaw = referrer,
                sharedId = sharedId,
                sharedDay = sharedDay,
                landingEnded = flags and LANDING_ENDED != 0,
                whereFound = WhereFound.entries.getOrNull(whereFound - 1),
                whereFoundSeed = seed,
            )
        } catch (_: MalformedException) {
            null
        } ?: return Decoded.Refused(Refusal.Malformed)
        return Decoded.Ok(state)
    }

    private fun ByteWriter.string(s: String) {
        val b = s.encodeToByteArray()
        u16(b.size)
        bytes(b)
    }

    private fun ByteReader.string(): String {
        val length = u16()
        if (length > remaining) throw MalformedException()
        return ByteArray(length) { u8().toByte() }.decodeToString()
    }
}
