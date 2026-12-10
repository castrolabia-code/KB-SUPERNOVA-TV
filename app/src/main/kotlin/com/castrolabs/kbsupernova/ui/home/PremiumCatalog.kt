package com.castrolabs.kbsupernova.ui.home

/**
 * Catálogo informativo de señales comerciales. NO se reproducen: no existe en esta app
 * una integración legítima con sus proveedores. Sólo se muestra el nombre (sin logos
 * de marcas) y cómo acceder legalmente.
 */
data class PremiumInfo(val name: String, val access: String)

val PremiumCatalog = listOf(
    PremiumInfo("HBO", "Disponible mediante suscripción en cableoperadores o servicio oficial."),
    PremiumInfo("ESPN", "Disponible mediante cableoperadores o la plataforma oficial del canal."),
    PremiumInfo("TNT Sports", "Requiere paquete premium de tu proveedor de TV."),
    PremiumInfo("Fox Sports", "Disponible mediante cableoperadores."),
    PremiumInfo("TyC Sports", "Disponible mediante cableoperadores."),
    PremiumInfo("Warner Channel", "Disponible mediante cableoperadores."),
    PremiumInfo("Discovery Channel", "Disponible mediante cableoperadores."),
)
