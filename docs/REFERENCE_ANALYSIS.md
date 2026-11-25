# Reference analysis (design reference only)

Source: `D:\Duolingo v6.107.1 (Premium).apk` (SHA-256 `edf18d5c…c87cef`), inspected statically with REA
(JADX-backed manifest/class inventory). The APK was **not executed** and no code, art, audio, strings,
or branding were copied. Only the *shape* of the product (screen types, flows, exercise categories)
informed MultiLingo, which is an independent implementation with its own name, content and visuals.

REA evidence IDs: manifest/components `ev_94e233d3…`, challenge classes `ev_214d5340…`,
home classes `ev_bf33b959…`, onboarding classes `ev_ee9c818f…`.

## Observations (from class/component names; static only)

| Area | What the shipped artifact declares | Notes |
|---|---|---|
| Entry | `splash.LaunchActivity` (exported, launcher) → `onboarding.WelcomeFlowActivity` | Splash then a multi-step welcome flow. |
| Onboarding steps | `WelcomeDuoFragment`, `WelcomeForkFragment`, `CoursePickerFragment`, `FromLanguageFragment`, `MotivationFragment`, `PriorProficiencyFragment`, `XpGoalOption`, `CoachGoalFragment`, `NotificationOptInFragment`, `BasicsPlacementSplashFragment`, `AcquisitionSurveyFragment` | Welcome → course → motivation → prior proficiency → daily goal → notifications → first lesson or placement. |
| Home | `home.HomeFragment`, `DuoTabView`, toolbar items `FlagToolbarItemView`, `StreakToolbarItemView`, `CurrencyToolbarItemView`, `OfflineNotificationView` | Bottom tabs; top bar with course flag, streak, currency; offline banner. |
| Learning path | `home.path.PathFragment`, `SectionOverviewActivity`, `GrammarConceptView`, `PathPopupActionView`, `PathChestRewardActivity`, `explanations.GuidebookActivity`, `SkillTipActivity` | Vertical path of nodes grouped into units/sections, a popup to start a node, unit "guidebook" tips. |
| Session | `session.SessionActivity`, `MistakesPracticeActivity`, `unitexplained.UnitReviewExplainedActivity`, `ComboIndicatorView` | One lesson runner hosting challenge fragments; separate mistakes practice; combo indicator. |
| Exercise types | `SelectFragment`, `AssistFragment`/`ReverseAssistFragment`, `TranslateFragment`, `match.ShortMatchFragment`/`ExtendedMatchFragment`, `ListenTapFragment`, `ListenFragment`, `ListenCompleteFragment`, `GapFillFragment`, `TapCompleteFragment`, `TypeCompleteFragment`, `TapClozeFragment`, `TypeClozeFragment`, `SpeakFragment`, `DialogueFragment`, `ReadComprehensionFragment`, `NameFragment`, `DefinitionFragment`, `charactertrace.*` | Multiple choice, picture select, translate with word bank or keyboard, match pairs, listen-and-tap, fill-in-the-blank, speak, dialogue, reading comprehension. |
| Session end / streaks | `streak.drawer.StreakDrawerWrapperActivity`, `home.dialogs.StreakFreezeDialogFragment`, `StreakRepairDialogFragment`, `streak.earnback.*`, `xpboost.*` | Streak drawer, streak freeze, streak repair, XP rewards. |
| Settings | `settings.SettingsActivity`, `NotificationPreferencesActivity`, `privacy.DeleteAccountActivity` | Settings, notifications, account deletion. |
| Offline | `core.offline.ui.MaintenanceActivity`, `OfflineNotificationView` | Offline/maintenance states are first-class. |
| Out of scope | `plus.*` (subscription), `energy.*`/`RewardedVideo*` (monetized energy/ads), `leagues.*`, `profile.addfriendsflow.*`, `ai.*`, `chess.*`, `math.*`, `music.*`, `stories.*`, `duoradio.*` | Paywalls, ads, social and other subjects. Not reproduced. |

## Inferences (design patterns adopted, reimplemented independently)

- **Lesson loop**: prompt → answer → **Check** → feedback banner (correct, or the right answer) → **Continue**. Missed items come back at the end of the same lesson.
- **Path**: units with headers and tips; lessons unlock in order; done lessons can be replayed.
- **Motivation**: XP per lesson, a daily XP goal, a day streak with freezes, a combo counter.
- **Review**: missed items are collected and can be practiced; correct answers there clear them.

## Unknowns / not inferable from a static scan

- Exact spacing, colors, motion timings and copy (deliberately not extracted; MultiLingo uses its own).
- Server-side course content, grading rules, spaced repetition and XP formulas (MultiLingo defines its own, documented in the README).
- Speech grading. MultiLingo uses on-device text-to-speech only; speaking exercises are not implemented.
