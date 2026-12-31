package com.example.ui.launcher

import androidx.compose.ui.unit.LayoutDirection
import com.example.engine.LauncherTab
import com.example.engine.SettingsSection

data class LocalizedLauncherStrings(
    val layoutDirection: LayoutDirection,
    val downloads: String,
    val settings: String,
    val launch: String,
    val settingsTitle: String,
    val autoSaved: String,
    val resetDefaults: String,
    val testNotification: String,
    val tabLabels: Map<LauncherTab, String>,
    val sectionLabels: Map<SettingsSection, String>,
)

object LauncherLocalization {
    fun forLanguage(language: String): LocalizedLauncherStrings {
        return when {
            language.contains("Arabic", ignoreCase = true) || language.contains("العربية") ->
                LocalizedLauncherStrings(
                    layoutDirection = LayoutDirection.Rtl,
                    downloads = "التنزيلات",
                    settings = "الإعدادات",
                    launch = "تشغيل",
                    settingsTitle = "الإعدادات",
                    autoSaved = "حفظ تلقائي",
                    resetDefaults = "إعادة الافتراضي",
                    testNotification = "اختبار الإشعار",
                    tabLabels = mapOf(
                        LauncherTab.NEWS to "الأخبار",
                        LauncherTab.SAMPLES to "العينات",
                        LauncherTab.MARKETPLACE to "المتجر",
                        LauncherTab.LIBRARY to "المكتبة",
                        LauncherTab.TWINMOTION to "الاستوديو",
                        LauncherTab.REALITY_CAPTURE to "الاستيراد",
                    ),
                    sectionLabels = mapOf(
                        SettingsSection.GENERAL to "عام",
                        SettingsSection.DOWNLOADS to "التنزيلات",
                        SettingsSection.INSTALL_LOCATIONS to "مسارات التثبيت",
                        SettingsSection.PROJECTS to "المشاريع",
                        SettingsSection.ENGINE_UPDATES to "تحديثات المحرك",
                        SettingsSection.NOTIFICATIONS to "الإشعارات",
                        SettingsSection.ABOUT to "حول المحرك",
                    ),
                )
            language.contains("Français", ignoreCase = true) ->
                LocalizedLauncherStrings(
                    layoutDirection = LayoutDirection.Ltr,
                    downloads = "Téléchargements",
                    settings = "Paramètres",
                    launch = "Lancer",
                    settingsTitle = "PARAMÈTRES",
                    autoSaved = "ENREGISTRÉ",
                    resetDefaults = "Réinitialiser",
                    testNotification = "Tester l'alerte",
                    tabLabels = mapOf(
                        LauncherTab.NEWS to "Actualités",
                        LauncherTab.SAMPLES to "Exemples",
                        LauncherTab.MARKETPLACE to "Boutique",
                        LauncherTab.LIBRARY to "Bibliothèque",
                        LauncherTab.TWINMOTION to "Twinmotion",
                        LauncherTab.REALITY_CAPTURE to "RealityCapture",
                    ),
                    sectionLabels = mapOf(
                        SettingsSection.GENERAL to "Général",
                        SettingsSection.DOWNLOADS to "Téléchargements",
                        SettingsSection.INSTALL_LOCATIONS to "Emplacements",
                        SettingsSection.PROJECTS to "Projets",
                        SettingsSection.ENGINE_UPDATES to "Mises à jour",
                        SettingsSection.NOTIFICATIONS to "Notifications",
                        SettingsSection.ABOUT to "À propos",
                    ),
                )
            language.contains("Deutsch", ignoreCase = true) ->
                LocalizedLauncherStrings(
                    layoutDirection = LayoutDirection.Ltr,
                    downloads = "Downloads",
                    settings = "Einstellungen",
                    launch = "Starten",
                    settingsTitle = "EINSTELLUNGEN",
                    autoSaved = "GESPEICHERT",
                    resetDefaults = "Zurücksetzen",
                    testNotification = "Testmeldung",
                    tabLabels = mapOf(
                        LauncherTab.NEWS to "Neuigkeiten",
                        LauncherTab.SAMPLES to "Beispiele",
                        LauncherTab.MARKETPLACE to "Marktplatz",
                        LauncherTab.LIBRARY to "Bibliothek",
                        LauncherTab.TWINMOTION to "Twinmotion",
                        LauncherTab.REALITY_CAPTURE to "RealityCapture",
                    ),
                    sectionLabels = mapOf(
                        SettingsSection.GENERAL to "Allgemein",
                        SettingsSection.DOWNLOADS to "Downloads",
                        SettingsSection.INSTALL_LOCATIONS to "Installationsorte",
                        SettingsSection.PROJECTS to "Projekte",
                        SettingsSection.ENGINE_UPDATES to "Engine-Updates",
                        SettingsSection.NOTIFICATIONS to "Benachrichtigungen",
                        SettingsSection.ABOUT to "Über",
                    ),
                )
            language.contains("Español", ignoreCase = true) ->
                LocalizedLauncherStrings(
                    layoutDirection = LayoutDirection.Ltr,
                    downloads = "Descargas",
                    settings = "Ajustes",
                    launch = "Iniciar",
                    settingsTitle = "AJUSTES",
                    autoSaved = "GUARDADO",
                    resetDefaults = "Restablecer",
                    testNotification = "Probar alerta",
                    tabLabels = mapOf(
                        LauncherTab.NEWS to "Noticias",
                        LauncherTab.SAMPLES to "Ejemplos",
                        LauncherTab.MARKETPLACE to "Tienda",
                        LauncherTab.LIBRARY to "Biblioteca",
                        LauncherTab.TWINMOTION to "Twinmotion",
                        LauncherTab.REALITY_CAPTURE to "RealityCapture",
                    ),
                    sectionLabels = mapOf(
                        SettingsSection.GENERAL to "General",
                        SettingsSection.DOWNLOADS to "Descargas",
                        SettingsSection.INSTALL_LOCATIONS to "Instalaciones",
                        SettingsSection.PROJECTS to "Proyectos",
                        SettingsSection.ENGINE_UPDATES to "Actualizaciones",
                        SettingsSection.NOTIFICATIONS to "Notificaciones",
                        SettingsSection.ABOUT to "Acerca de",
                    ),
                )
            else ->
                LocalizedLauncherStrings(
                    layoutDirection = LayoutDirection.Ltr,
                    downloads = "Downloads",
                    settings = "Settings",
                    launch = "Launch",
                    settingsTitle = "SETTINGS",
                    autoSaved = "AUTO-SAVED",
                    resetDefaults = "Reset to Defaults",
                    testNotification = "Test Notification",
                    tabLabels = LauncherTab.entries.associateWith { it.title },
                    sectionLabels = SettingsSection.entries.associateWith { it.title },
                )
        }
    }
}
