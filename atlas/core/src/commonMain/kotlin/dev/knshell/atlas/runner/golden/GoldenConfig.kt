package dev.knshell.atlas.runner.golden

/**
 * How this atlas runs its own golden check, as the Gradle plugin wrote it beside the executable
 * (`atlas-golden.properties`).
 */
data class GoldenConfig(
    val compositor: String,
    val goldens: String,
    val output: String,
    /** The environment the pictures are drawn in. */
    val environment: Map<String, String>,
    /** Why nothing may be drawn: the declared fonts are not all there. */
    val fontsProblem: String? = null,
    /** How many processes may share a run. */
    val workers: Int = 1,
) {
    /**
     * The check of the atlas executable [binary], on a private display without a screen, with its
     * pictures in [into]. [filter] narrows it to one group or story.
     */
    fun command(binary: String, into: String = output, filter: String? = null, live: String? = null): List<String> {
        val run = listOf(binary, "--golden=$goldens", "--golden-out=$into")
        // A run that is watched moment by moment is one script: nothing to share out.
        val start = if (workers > 1 && live == null) {
            // This process draws nothing; it starts the compositors of its workers.
            run + listOf("--workers=$workers", "--compositor=$compositor")
        } else {
            listOf(compositor, "--") + run
        }
        return start + listOfNotNull(filter?.let { "--story=$it" }, live?.let { "--live=$it" })
    }

    companion object {
        const val FILE_NAME = "atlas-golden.properties"

        /** `key=value` lines; `env.X=…` are the environment. `null` when a required key is missing. */
        fun parse(text: String): GoldenConfig? {
            val entries = text.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            return GoldenConfig(
                compositor = entries["compositor"] ?: return null,
                goldens = entries["goldens"] ?: return null,
                output = entries["output"] ?: return null,
                environment = entries.filterKeys { it.startsWith("env.") }.mapKeys { it.key.removePrefix("env.") },
                fontsProblem = entries["fontsProblem"],
                workers = entries["workers"]?.toIntOrNull() ?: 1,
            )
        }
    }
}
