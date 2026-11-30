package dev.knshell.app.core.format

/** A unit of a byte count: decimal ones are powers of 1000, binary ones (`KiB`…) powers of 1024. */
enum class ByteUnit(val bytes: ULong) {
    B(1uL),

    KB(1_000uL),
    MB(1_000_000uL),
    GB(1_000_000_000uL),
    TB(1_000_000_000_000uL),

    KiB(1uL shl 10),
    MiB(1uL shl 20),
    GiB(1uL shl 30),
    TiB(1uL shl 40),
}

/** This byte count in [unit]s, with the fraction: `1536uL.toUnit(ByteUnit.KiB) == 1.5f`. */
fun ULong.toUnit(unit: ByteUnit): Float = (toDouble() / unit.bytes.toDouble()).toFloat()
