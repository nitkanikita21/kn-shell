package dev.knshell.atlas.gradle

import org.gradle.api.GradleException

/** The name of the setting that is a matter of the machine: in `local.properties` or with `-P`. */
internal const val WORKERS_PROPERTY = "atlas.goldenWorkers"

/** How many processes share a golden run when nothing says: a memory of a few hundred megabytes. */
private const val DEFAULT_WORKERS = 4

/**
 * How many processes may share a golden run on this machine. The Gradle property [property] wins
 * over [local], the line of `local.properties`; both over [declared], what the module asks for; and
 * without any it is [DEFAULT_WORKERS], less on a machine with fewer than twice as many processors.
 */
internal fun goldenWorkers(property: String?, local: String?, declared: Int?, processors: Int): Int {
    fun checked(value: Int?, text: String, source: String): Int =
        value?.takeIf { it >= 1 }
            ?: throw GradleException("$source says $text golden workers; it has to be a whole number, 1 or more")
    return when {
        property != null -> checked(property.trim().toIntOrNull(), "\"$property\"", "-P$WORKERS_PROPERTY")
        local != null -> checked(local.trim().toIntOrNull(), "\"$local\"", "$WORKERS_PROPERTY in local.properties")
        declared != null -> checked(declared, "$declared", "atlas { goldenWorkers }")
        else -> (processors / 2).coerceIn(1, DEFAULT_WORKERS)
    }
}
