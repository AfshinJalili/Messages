# AFSH Messages — Official Illustration & Character System

This document locks the official editorial illustration language for **AFSH Messages** (`com.afsh.messages`), including character design principles, palette mapping, screen usage, and reproducible generation prompts.

## 1. Visual Language (Locked)

- **Art Style:** Soft matte-gouache / textured editorial character illustration with clean, expressive silhouettes and gentle airbrushed/grain shading.
- **Unified Mascot:** One consistent protagonist across character scenes — a young woman with a blonde bob and dark roots, silver hair clips, burgundy and charcoal-black outfits, and silver accessories — in varied dynamic poses tailored to each screen.
- **Proportions & Mood:** Expressive, relaxed, modern poses — never copy-pasted standing poses — tailored to every onboarding and empty-state screen.
- **Background:** 100% transparent alpha WebP (`app/src/main/assets/illustrations/<name>.webp` and `<name>_dark.webp`, and the same names in `illustrations/coral/`; 448×448 px, 5% margin) so every illustration adapts to both Light (`#FFFFFF` / `#F0F4F9`) and Dark (`#131314` / `#1E1F20`) Material 3 surfaces.
- **Typography rule:** Illustrations never contain baked-in text, letters, or numbers so they work identically in English (LTR) and Persian (RTL).

## 2. Palette Mapping (Character + GM3 Prop Tokens)

Props and UI accents use the static Material 3 palette defined in `commons/src/main/res/values/colors.xml` and `DESIGN.md`, paired with the mascot's signature burgundy and charcoal wardrobe:

| Role | Hex | Usage in Illustrations |
| --- | --- | --- |
| Primary Cobalt | `#0B57D0` | Smartphones, paper airplanes, mug (`empty_unread`) |
| Primary Container Sky | `#D3E3FD` | Speech bubbles, calendar cards, archive boxes, speech-cloud, lounge cushion, spam aura |
| Secondary Container Cyan | `#C2E7FF` | Wispy motion trails, sparkles, contact card |
| Tertiary Container Mint | `#C4EED0` | Shields, magnifying glasses, padlocks, clocks, stars, bells, sprouts |
| Burgundy & Charcoal | `#5C1724` / `#1F2937` | Mascot jacket, knitwear, trousers, boots, and hair roots |
| Muted Coral-Red | `#B3261E` | Spam/ad envelopes and muted notification bells only |

### The coral set

With a red, single or white launcher icon the app uses its coral palette, and the drawings follow. `tools/export_coral_illustrations.py` makes that set from the files above: it changes only blue and mint pixels, so the character, her clothes and the shading stay identical.

| Blue set | Coral set |
| --- | --- |
| Cobalt | Crimson |
| Sky, cyan | Blush |
| Mint | Amber |
| Sky aura in `onboarding_spam` | Gold, so it stays apart from the red spam envelopes |

Never edit a file in `illustrations/coral/` by hand: change the blue one and run the tool.

### One body size

The figure fills the 448 px square differently in each pose, so her size in the file differs too: sitting or lying she is drawn up to 21% larger than standing. `AfshIllustration.characterScale` records that, and `AfshIllustrationImage` divides by it, so she is equally tall everywhere in the app. For a new drawing, measure her face (brow to chin) against `onboarding_welcome` and set `characterScale` to the ratio; `drawnHeight` is the height of the drawing in the file, without its margin. Do not compare the height of the whole figure; it changes with the pose. `IllustrationChecks` fails if the numbers do not match the file, or if the drawing is wider or taller than the shared slot.

## 3. Character Cast & Screen Catalog

All illustrations are owned by `ui/components/AfshIllustration.kt` (`enum class AfshIllustration`).

| Enum Entry | Asset File (`+ _dark`) | Screen(s) | Visual Story |
| --- | --- | --- | --- |
| `OnboardingWelcome` | `onboarding_welcome.webp` | `FirstRunScreen` (Slide 1) | Mascot in a burgundy leather jacket and black trousers standing casually while holding her phone surrounded by floating sky-blue and mint speech bubbles. |
| `OnboardingPrivacy` | `onboarding_privacy.webp` | `FirstRunScreen` (Slide 2) | Mascot in a dark cardigan kneeling comfortably while holding a glowing cobalt smartphone beneath a floating translucent mint padlock and sky-blue crossed-out cloud icon. |
| `OnboardingSpam` | `onboarding_spam.webp` | `FirstRunScreen` (Slide 3), `SpamScreen` (Empty) | Mascot in a striped burgundy-and-black sweater sitting cross-legged with a white wireless earbud and eyes peacefully closed inside a luminous protective aura sphere while tiny coral-red spam envelopes and bells bounce harmlessly outside. |
| `OnboardingCalendar` | `onboarding_calendar.webp` | `FirstRunScreen` (Slide 4) | Mascot in a black sweater and burgundy trousers lounging sideways on a sky-blue cushion, reaching up to tap a floating minimalist calendar card and mint clock as a cobalt paper airplane launches upward. |
| `OnboardingPermissions` | `onboarding_permissions_alt.webp` | `FirstRunScreen` (Step 2: Permissions) | Mascot in a burgundy blazer gesturing casually beside a floating sky-blue contacts card and glowing mint notification bell. |
| `EmptyInbox` | `empty_inbox.webp` | `InboxScreen` (`All` empty) | Mascot lounging comfortably on a soft sky-blue speech-bubble cloud beside a steaming dark mug as a cobalt paper airplane glides overhead. |
| `EmptySearch` | `empty_search_alt.webp` | `SearchScreen` (No matches) | Mascot with a high bun and round glasses standing while holding a mint-green magnifying glass surrounded by floating sky-blue speech bubbles. |
| `EmptyArchive` | `empty_archive.webp` | `ArchiveScreen` (Empty) | Mascot with a high bun in a cable-knit burgundy sweater leaning casually on two stacked sky-blue archive boxes while holding a glowing mint star above her palm. |
| `EmptyStarred` | `empty_starred.webp` | `StarredScreen` (Empty) | Mascot with a high bun in a cable-knit burgundy sweater standing casually while presenting a glowing mint star surrounded by floating sky-blue speech bubbles. |
| `EmptyUnread` | `empty_unread.webp` | `InboxScreen` (`Unread` empty) | Mascot in a burgundy sweater sitting relaxed with a steaming dark mug, tiny mint sprout, cobalt paper airplane launching from her hand, and a scalloped mint double-checkmark badge above. |

## 4. Reproducible Generation Guidelines

When adding a new screen illustration (for example, `RecycleBin`, `AppLock`, or a character-matched `EmptyUnread`), use `onboarding_welcome` as the visual style and character reference:

> **Style Lock Prefix:**
> *"Match the EXACT soft matte-gouache illustration style, character design (same young woman with blonde bob, dark roots, silver hair clips, burgundy and charcoal-black outfit, silver jewelry), subtle grain shading, GM3 prop palette (cobalt blue `#0B57D0`, soft sky blue `#D3E3FD`, pale cyan `#C2E7FF`, mint green `#C4EED0`), and floating wispy trails and diamond sparkles. Export with clean transparent background (never chroma-key dark backgrounds), no text, no letters, no numbers, no watermark."*

## 5. Exporting & Installing Assets

1. Export each illustration with a clean transparent alpha background (448×448 px, 5% transparent margin) as lossy WebP (`quality = 86`, `method = 6`), in both light (`<name>.webp`) and dark-surface-tuned (`<name>_dark.webp`) variants.
2. Place all `.webp` files in `app/src/main/assets/illustrations/`:
   - `onboarding_welcome.webp` / `onboarding_welcome_dark.webp`
   - `onboarding_privacy.webp` / `onboarding_privacy_dark.webp`
   - `onboarding_spam.webp` / `onboarding_spam_dark.webp`
   - `onboarding_calendar.webp` / `onboarding_calendar_dark.webp`
   - `onboarding_permissions.webp` / `onboarding_permissions_dark.webp` (`onboarding_permissions_alt.webp` / `onboarding_permissions_alt_dark.webp`)
   - `empty_inbox.webp` / `empty_inbox_dark.webp`
   - `empty_search.webp` / `empty_search_dark.webp` (`empty_search_alt.webp` / `empty_search_alt_dark.webp`)
   - `empty_archive.webp` / `empty_archive_dark.webp`
   - `empty_starred.webp` / `empty_starred_dark.webp`
   - `empty_unread.webp` / `empty_unread_dark.webp` (`empty_unread_alt.webp` / `empty_unread_alt_dark.webp`)
3. Run `tools/export_coral_illustrations.py <name> <name>_dark` for the coral set, and set the entry's `characterScale` and `drawnHeight` (section 2).
4. `AfshIllustrationImage` loads each `.webp` once off the main thread through an in-memory `LruCache` and gracefully falls back to a Material 3 icon medallion if an asset file is absent (e.g. in Compose previews).
