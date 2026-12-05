package com.auratv.launcher.ui

import org.robolectric.annotation.Config

/**
 * Les mêmes parcours de l'accueil que [HomeScreenshotTest], dans la configuration de la télé TCL
 * « UnionTV » de docs/perf-tcl-tv.md : Android TV 9 (API 28), écran 1280×720 à 213 dpi (tvdpi).
 * Captures dans app/build/ecrans-sdk28-1279x718 (non versionnées : Robolectric arrondit 961×540 dp
 * un pixel en dessous de l'écran réel).
 */
@Config(sdk = [28], qualifiers = "w961dp-h540dp-land-tvdpi")
class HomeOnTclTvTest : HomeScreenshotTest()
