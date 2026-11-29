package dev.knshell.atlas.processor

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.Visibility

private const val ITEM = "dev.knshell.atlas.core.CatalogItem"
private const val CONTROLS = "dev.knshell.atlas.core.AtlasControls"

/** The options the Gradle plugin passes. */
private const val TITLE_OPTION = "atlas.title"
private const val CATEGORIES_OPTION = "atlas.categories"

/** Between categories in their option: a character no name has. */
private const val SEPARATOR = '|'

class CatalogProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        CatalogProcessor(environment.codeGenerator, environment.logger, environment.options)
}

/**
 * Finds every top level `val` of the atlas sources that is not private and holds a story group, a
 * canvas or the controls of the surroundings, and writes the catalog and the `main` that has them.
 */
internal class CatalogProcessor(
    private val generator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>,
) : SymbolProcessor {
    private var written = false

    override fun process(resolver: Resolver): List<KSAnnotated> {
        // The declarations are all there in the first round; the next one sees what this one wrote.
        if (written) return emptyList()
        written = true

        val itemType = resolver.type(ITEM)
        val controlsType = resolver.type(CONTROLS)
        if (itemType == null || controlsType == null) {
            logger.error("atlas: $ITEM is not on the class path of the atlas; set `atlas { core = … }`")
            return emptyList()
        }

        val files = resolver.getAllFiles().toList()
        val items = mutableListOf<Declaration>()
        val controls = mutableListOf<Declaration>()
        files.asSequence()
            .flatMap { it.declarations }
            .filterIsInstance<KSPropertyDeclaration>()
            .filter { it.extensionReceiver == null && it.getVisibility() in VISIBLE }
            .forEach { property ->
                val type = property.type.resolve()
                // A broken type is the compiler's to report; guessing here would hide the error.
                if (type.isError || type.isMarkedNullable) return@forEach
                val found = Declaration(property.packageName.asString(), property.simpleName.asString())
                when {
                    itemType.isAssignableFrom(type) -> items += found
                    controlsType.isAssignableFrom(type) -> controls += found
                }
            }

        if (controls.size > 1) {
            logger.error(
                "atlas: one catalog has one set of controls, found ${controls.sorted().joinToString { it.qualified }}; " +
                    "make all but one private",
            )
            return emptyList()
        }
        val source = catalogSource(
            items,
            controls.singleOrNull(),
            title = options[TITLE_OPTION] ?: "atlas",
            categories = options[CATEGORIES_OPTION].orEmpty().split(SEPARATOR).filter { it.isNotEmpty() },
        )
        // Made of all files: a declaration added anywhere changes the catalog.
        generator.createNewFile(Dependencies(true, *files.toTypedArray()), GENERATED_PACKAGE, "AtlasCatalog")
            .use { it.write(source.toByteArray()) }
        return emptyList()
    }

    private fun Resolver.type(name: String): KSType? =
        getClassDeclarationByName(getKSNameFromString(name))?.asStarProjectedType()

    private fun KSPropertyDeclaration.getVisibility(): Visibility = when {
        com.google.devtools.ksp.symbol.Modifier.PRIVATE in modifiers -> Visibility.PRIVATE
        com.google.devtools.ksp.symbol.Modifier.INTERNAL in modifiers -> Visibility.INTERNAL
        else -> Visibility.PUBLIC
    }

    private companion object {
        val VISIBLE = setOf(Visibility.PUBLIC, Visibility.INTERNAL)
    }
}
