# Periodical (月经周期日历) Style D · Motion & Interaction Spec

Target Platform: Android (API 23–37, View / Canvas native stack)
Visual Baseline: `design/periodical_style_d.haoke-ui.json` (Style D — Frosted Botanical Glass)

## Motion Principles
- **Calm, fluid, zero-jank**: All animations drive GPU compositor properties (`translationX`, `alpha`, `scaleX`, `scaleY`) or lightweight `CycleRingView` progress sweep — never mutating `blurRadius`, `shadowRadius`, or layout bounds per frame.
- **Business-state first**: Database writes, period marks, backup/restore, and update checks commit independently of animation end callbacks.
- **Reduced motion compliance**: Check `ValueAnimator.areAnimatorsEnabled()` (system Animator Duration Scale); when disabled, snap immediately to final state without stalling callbacks.

## Motion Catalog

| Motion ID | Target Object ID | Trigger & Precondition | Start -> Target | Properties / Curve / Duration | Interruption / Reverse | Reduced Motion |
|---|---|---|---|---|---|---|
| `M1_MONTH_FLIP` | `mainwidget` (`ViewFlipper`) | Horizontal swipe or `<` / `>` button on calendar | Outgoing month -> Incoming month | `translationX` ±100% + `alpha` 1->0.4 / 0.4->1, `DecelerateInterpolator(1.6)`, `220ms` | Rapid taps replace active animation cleanly and render latest `yearCurrent`/`monthCurrent` | Instant month swap |
| `M2_CYCLE_RING` | `cycle_ring_view` (`CycleRingView`) | Home open / cycle update | `0%` -> actual `cycleDay / cycleAverage` sweep | Sweep angle float `ValueAnimator`, `DecelerateInterpolator(1.8)`, `420ms` | Cancel previous animator before starting new sweep; snap on `onDetachedFromWindow` | Instant final sweep |
| `M3_CTA_PRESS` | `btn_log_today_primary`, `btn_stats_secondary`, `btn_drawer_menu`, `btn_stats_top`, `buttontoday` | Touch `ACTION_DOWN` / `UP` / `CANCEL` | `scale 1.0` -> `0.97` -> `1.0` | `scaleX`/`scaleY`, `90ms` down / `130ms` release (`DecelerateInterpolator`) + system ripple | `ACTION_CANCEL` / slide-out immediately restores `1.0` without firing action | Ripple only, no scale |
| `M4_CELL_TOUCH` | `CalendarCell` (`cal01`..`cal42`) | Tap (quick dialog or direct details) / Long-press (direct details) | Pressed highlight tint -> settled phase band | Native rounded foreground ripple + immediate state redraw on DB change | Rapid taps reuse latest cell date; invisible padding cells ignore touch | Instant redraw |
| `M5_DRAWER_SLIDE` | `drawer_layout` / `nav_view` | Menu button or left-edge swipe | Closed -> Open (`GravityCompat.START`) | Native `DrawerLayout` spring/scrim gesture tracking (`scrimColor = #4D1A1826`) | Fully interruptible finger-follow; Back closes drawer before exiting app | Native drawer snap |
| `M6_DIALOG_FADE` | All `AlertDialog` & `DialogFragment` (Calendar edit, Backup/Restore, PIN, Custom Tag, Haoke Update) | Action trigger | `alpha 0, scale 0.96` -> `alpha 1, scale 1.0` + `dimAmount 0.48` | Material/AppCompat frosted dialog window animation (`180ms` in / `130ms` out) | Back / tap outside cancels cleanly without mutating DB; restore/PIN preserve confirmation rules | Instant show/dismiss |
| `M7_SUBPAGE_NAV` | `DetailsActivity`, `InfoActivity`, `ListActivity`, `ListDetailsActivity`, `SettingsActivity`, `HelpActivity`, `AboutActivity` | Card/button/menu entry | Current Activity -> Target Activity | Standard Android predictive-back / AppCompat activity transition | Supports Android 14+ predictive back cleanly; unsaved notes flush on `onPause` | System reduced-motion |
| `M8_LOCK_GATE` | `LockScreenActivity` | Cold start or return >10s background when PIN enabled | Locked overlay -> Unlocked screen | PIN verify / BiometricPrompt -> immediate `finish()` with clean fade (`120ms`); wrong PIN subtle horizontal shake (`±8dp`, `240ms`) | Back moves task to background to prevent bypass; SAF/permission prompts suppress single relock | No shake; instant unlock |
| `M9_WIDGET_SYNC` | `PeriodicalWidgetProvider` (`widget_periodical`) | Period add/remove, settings/language/discreet toggle, boot/day tick | Stale `RemoteViews` -> Fresh cycle countdown | Immediate `AppWidgetManager.updateAppWidget` push (no polling) | Idempotent overwrite | Static update |
