package com.vangeaux.lagrange.navigation

import kotlin.reflect.KClass

/** Read-only metadata for a registered destination type. */
internal interface RegisteredDestinationSpec {
    val key: String
    val kind: PresentationKind
    val modalKind: ModalKind?
    val modalTagKey: String?
    val attributeKey: String

    fun titleKeyFor(destination: AppDestination): String
}

/**
 * Central declaration for one destination type.
 *
 * Title resolution returns a stable text key that the presentation layer maps to localized
 * strings. Entity names remain data supplied by the caller and are never embedded in the route.
 */
internal data class DestinationSpec<D : AppDestination>(
    override val key: String,
    override val kind: PresentationKind,
    val titleKey: (D) -> String,
    override val modalKind: ModalKind? = null,
    override val modalTagKey: String? = null,
    override val attributeKey: String = key
) : RegisteredDestinationSpec {
    @Suppress("UNCHECKED_CAST")
    override fun titleKeyFor(destination: AppDestination): String =
        titleKey(destination as D)
}

internal class DestinationRegistration internal constructor(
    val destinationType: KClass<out AppDestination>,
    val spec: RegisteredDestinationSpec
)

internal inline fun <reified D : AppDestination> registerDestination(
    key: String,
    kind: PresentationKind,
    modalKind: ModalKind? = null,
    modalTagKey: String? = null,
    attributeKey: String? = null,
    noinline titleKey: (D) -> String
): DestinationRegistration = DestinationRegistration(
    destinationType = D::class,
    spec = DestinationSpec(
        key = key,
        kind = kind,
        titleKey = titleKey,
        modalKind = modalKind,
        modalTagKey = modalTagKey,
        attributeKey = attributeKey ?: key
    )
)

/**
 * Single registry for destination metadata.
 *
 * Navigation policy consumers read kind, title key, modal kind, and breadcrumb tag from this
 * table instead of repeating per-page conditions in each composable.
 */
internal class DestinationSitemap(
    registrations: List<DestinationRegistration>
) {
    private val specsByType: Map<KClass<out AppDestination>, RegisteredDestinationSpec>

    init {
        val duplicateTypes = registrations
            .groupBy(DestinationRegistration::destinationType)
            .filterValues { it.size > 1 }
            .keys
        require(duplicateTypes.isEmpty()) {
            "Duplicate destination registrations: " +
                duplicateTypes.joinToString { it.simpleName.orEmpty() }
        }
        val duplicateKeys = registrations
            .groupBy { it.spec.key }
            .filterValues { it.size > 1 }
            .keys
        require(duplicateKeys.isEmpty()) {
            "Duplicate destination keys: ${duplicateKeys.joinToString()}"
        }
        specsByType = registrations.associate { it.destinationType to it.spec }
    }

    val registeredDestinationTypes: Set<KClass<out AppDestination>>
        get() = specsByType.keys

    val registeredModalKinds: Set<ModalKind>
        get() = specsByType.values.mapNotNullTo(linkedSetOf()) { it.modalKind }

    /**
     * Resolves a destination spec. Unknown destinations do not crash: they receive a safe
     * page-like fallback and [onMissing] gives the caller a place to record a debug warning.
     */
    fun specFor(
        destination: AppDestination,
        onMissing: (AppDestination) -> Unit = {}
    ): RegisteredDestinationSpec {
        val registered = specsByType[destination::class]
        if (registered != null) return registered
        onMissing(destination)
        return UnknownDestinationSpec
    }

    fun titleKeyFor(
        destination: AppDestination,
        onMissing: (AppDestination) -> Unit = {}
    ): String = specFor(destination, onMissing).titleKeyFor(destination)

    fun validate(): List<String> = buildList {
        if (!specsByType.containsKey(HomeDestination::class)) {
            add("HomeDestination must be registered.")
        }

        val rootByType = PrimaryRoot.entries.associateBy { it.destination()::class }
        PrimaryRoot.entries.forEach { root ->
            val spec = specsByType[root.destination()::class]
            if (spec == null) {
                add("Missing primary destination for $root.")
            } else if (spec.kind != PresentationKind.PRIMARY) {
                add("Primary destination ${spec.key} must use PresentationKind.PRIMARY.")
            }
        }

        specsByType.forEach { (type, spec) ->
            val expectedPrimary = type in rootByType
            if ((spec.kind == PresentationKind.PRIMARY) != expectedPrimary) {
                add(
                    "Destination ${spec.key} has kind ${spec.kind} but primary registration " +
                        "is $expectedPrimary."
                )
            }
            val isModal = spec.kind == PresentationKind.MODAL
            if (isModal && spec.modalKind == null) {
                add("Modal destination ${spec.key} must declare modalKind.")
            }
            if (isModal && spec.modalTagKey.isNullOrBlank()) {
                add("Modal destination ${spec.key} must declare modalTagKey.")
            }
            if (!isModal && spec.modalKind != null) {
                add("Non-modal destination ${spec.key} must not declare modalKind.")
            }
            if (!isModal && spec.modalTagKey != null) {
                add("Non-modal destination ${spec.key} must not declare modalTagKey.")
            }
        }

        ModalKind.entries.forEach { modalKind ->
            if (registeredModalKinds.none { it == modalKind }) {
                add("Missing destination registration for modal kind $modalKind.")
            }
        }
    }

    private data object UnknownDestinationSpec : RegisteredDestinationSpec {
        override val key = "unknown"
        override val kind = PresentationKind.PAGE
        override val modalKind: ModalKind? = null
        override val modalTagKey: String? = null
        override val attributeKey = "unknown"
        override fun titleKeyFor(destination: AppDestination) = "unknown"
    }
}
