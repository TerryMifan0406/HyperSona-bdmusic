# Upstream UI Code Notices

This project ports interface behavior and rendering code from the following
upstream projects. The original copyright and license notices remain with their
respective repositories.

## HyperLight

- Repository: https://github.com/KiminonawaResa/HyperLight
- Release inspected: `1.2.5(API-102)-LiquidGlass`
- Ported behavior: seven-page first-run guide structure, segmented progress
  indicator weights and spring motion, horizontal pager scaling, top/bottom
  controls, and page content ordering.
- Implementation: `shared/ui/src/commonMain/kotlin/com/musicfusion/ui/screens/HyperSonaOnboardingScreen.kt`

## HyperCeiler

- Repository: https://github.com/ReChronoRain/HyperCeiler
- License: AGPL-3.0 (repository root `LICENSE`); additional notices apply to
  specific bundled components.
- Ported behavior:
  - `AboutSettingsFragment`, `VersionCard`, and `AboutAnimationController`
    layout and scroll formulas.
  - `BgEffectPainter`, `BgEffectController`, `BgEffectDataManager`, and
    `bg_frag.glsl` dynamic background renderer and four device/theme palettes.
  - Miuix popup behavior as exposed through `HyperPopupWindow`,
    `PopupAnimHelper`, and `HyperPopupMenu` in the published HyperCeiler APK.
- Implementations:
  - `shared/ui/src/commonMain/kotlin/com/musicfusion/ui/screens/HyperSonaAboutScreen.kt`
  - `shared/ui/src/androidMain/kotlin/com/musicfusion/ui/teak/HyperCeilerBackground.android.kt`
  - `shared/ui/src/androidMain/kotlin/com/musicfusion/ui/teak/HyperCeilerShaderSource.kt`
  - `shared/ui/src/commonMain/kotlin/com/musicfusion/ui/teak/TeakHyperPopupMenu.kt`
