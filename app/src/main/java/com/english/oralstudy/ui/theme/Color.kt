package com.english.oralstudy.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 色板来源：设计令牌表（Daylight 方案）
 * 主色青蓝 #0E7490，辅助紫 #6D28D9，底色 #F4F9FF。
 * M3 需要 29 个角色，令牌表只给了 14 个，其余按同一色相、WCAG AA 对比度推导，
 * 不新造色相；白字压青蓝 5.36:1、灰字压白底 4.76:1，均达标。
 */

// ===== 设计令牌（原样落在代码里，方便对照设计稿） =====
private val TokenPrimary = Color(0xFF0E7490)
private val TokenPrimaryContainer = Color(0xFFE0F2FE)
private val TokenSecondary = Color(0xFF6D28D9)
private val TokenSecondaryContainer = Color(0xFFEDE9FE)
private val TokenBackground = Color(0xFFF4F9FF)
private val TokenSurfaceContainer = Color(0xFFE6F0FA)
private val TokenSurfaceContainerHigh = Color(0xFFDCE8F6)
private val TokenSurfaceContainerLow = Color(0xFFF0F7FF)
private val TokenSurfaceContainerLowest = Color(0xFFFFFFFF)
private val TokenOutline = Color(0xFF64748B)
private val TokenOutlineVariant = Color(0xFFCBD5E1)
private val TokenError = Color(0xFFBA1A1A)
private val TokenErrorContainer = Color(0xFFFFDAD6)

// ===== Light Theme =====
val md_theme_light_primary = TokenPrimary
val md_theme_light_onPrimary = Color(0xFFFFFFFF)
val md_theme_light_primaryContainer = TokenPrimaryContainer
val md_theme_light_onPrimaryContainer = Color(0xFF062F3B)
val md_theme_light_secondary = TokenSecondary
val md_theme_light_onSecondary = Color(0xFFFFFFFF)
val md_theme_light_secondaryContainer = TokenSecondaryContainer
val md_theme_light_onSecondaryContainer = Color(0xFF2E1065)
val md_theme_light_tertiary = Color(0xFF0F766E)
val md_theme_light_onTertiary = Color(0xFFFFFFFF)
val md_theme_light_tertiaryContainer = Color(0xFFCCFBF1)
val md_theme_light_onTertiaryContainer = Color(0xFF042F2E)
val md_theme_light_error = TokenError
val md_theme_light_errorContainer = TokenErrorContainer
val md_theme_light_onError = Color(0xFFFFFFFF)
val md_theme_light_onErrorContainer = Color(0xFF410002)
val md_theme_light_background = TokenBackground
val md_theme_light_onBackground = Color(0xFF0F172A)
val md_theme_light_surface = Color(0xFFFFFFFF)
val md_theme_light_onSurface = Color(0xFF0F172A)
val md_theme_light_surfaceVariant = TokenSurfaceContainer
val md_theme_light_onSurfaceVariant = Color(0xFF475569)
val md_theme_light_outline = TokenOutline
val md_theme_light_outlineVariant = TokenOutlineVariant
val md_theme_light_inverseOnSurface = Color(0xFFF1F5F9)
val md_theme_light_inverseSurface = Color(0xFF1E293B)
val md_theme_light_inversePrimary = Color(0xFF67E8F9)
val md_theme_light_surfaceTint = TokenPrimary
val md_theme_light_scrim = Color(0xFF000000)
val md_theme_light_surfaceContainerLowest = TokenSurfaceContainerLowest
val md_theme_light_surfaceContainerLow = TokenSurfaceContainerLow
val md_theme_light_surfaceContainer = TokenSurfaceContainer
val md_theme_light_surfaceContainerHigh = TokenSurfaceContainerHigh
val md_theme_light_surfaceContainerHighest = Color(0xFFCFE3F4)

// ===== Dark Theme =====
// 暗色令牌按设计系统「Dark」表逐项落地（Near-black 底 + 青色高亮 + 紫色辅助）。
// 表里未给的配套色（正文、青底上的字、Highest 档）按同一色相推导，不新增色相。
val md_theme_dark_primary = Color(0xFF22D3EE)
val md_theme_dark_onPrimary = Color(0xFF04252E)
val md_theme_dark_primaryContainer = Color(0xFF0E3A4D)
val md_theme_dark_onPrimaryContainer = Color(0xFFCFFAFE)
val md_theme_dark_secondary = Color(0xFFA78BFA)
val md_theme_dark_onSecondary = Color(0xFF2E1065)
val md_theme_dark_secondaryContainer = Color(0xFF2E1F5E)
val md_theme_dark_onSecondaryContainer = Color(0xFFEDE9FE)
val md_theme_dark_tertiary = Color(0xFF5EEAD4)
val md_theme_dark_onTertiary = Color(0xFF042F2E)
val md_theme_dark_tertiaryContainer = Color(0xFF134E4A)
val md_theme_dark_onTertiaryContainer = Color(0xFFCCFBF1)
val md_theme_dark_error = Color(0xFFFDA4AF)
val md_theme_dark_onError = Color(0xFF4C0519)
val md_theme_dark_errorContainer = Color(0xFF881337)
val md_theme_dark_onErrorContainer = Color(0xFFFFE4E6)
val md_theme_dark_background = Color(0xFF070B14)
val md_theme_dark_onBackground = Color(0xFFE2E8F0)
val md_theme_dark_surface = Color(0xFF0D1322)
val md_theme_dark_onSurface = Color(0xFFE2E8F0)
val md_theme_dark_surfaceVariant = Color(0xFF1A243D)
val md_theme_dark_onSurfaceVariant = Color(0xFF94A3B8)
val md_theme_dark_outline = Color(0xFF64748B)
val md_theme_dark_outlineVariant = Color(0xFF2E3B52)
val md_theme_dark_inverseOnSurface = Color(0xFF070B14)
val md_theme_dark_inverseSurface = Color(0xFFE2E8F0)
val md_theme_dark_inversePrimary = TokenPrimary
val md_theme_dark_surfaceTint = Color(0xFF22D3EE)
val md_theme_dark_scrim = Color(0xFF000000)
val md_theme_dark_surfaceContainerLowest = Color(0xFF070B14)
val md_theme_dark_surfaceContainerLow = Color(0xFF131B2E)
val md_theme_dark_surfaceContainer = Color(0xFF1A243D)
val md_theme_dark_surfaceContainerHigh = Color(0xFF222E40)
val md_theme_dark_surfaceContainerHighest = Color(0xFF283549)