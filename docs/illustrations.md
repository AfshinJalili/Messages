# AFSH Messages — Official Illustration & Character System

This document locks the official editorial illustration language for **AFSH Messages** (`com.afsh.messages`), including the two-character palette system, prop tokens, screen catalog, and reproducible generation guidelines.

## 1. Visual Language (Locked)

- **Art Style:** Soft matte-gouache / textured editorial character illustration with clean, expressive silhouettes and gentle airbrushed/grain shading.
- **Two Palette Mascots:** Each `AppPalette` ships its own consistent protagonist in the same studio art style, in varied dynamic poses tailored to each screen:
  - **Blue palette (`AppPalette.BLUE` — default Blue launcher icon):** A young woman with voluminous long dark espresso-brown curls, feathered natural dark brows, warm almond brown eyes, royal-cobalt / denim / navy and ivory outfits, cobalt-and-white high-top sneakers, pearl choker, silver jewelry, and a subtle warm citrus accent (miniature orange-slice dangle earrings and a tiny orange daisy tucked in her hair).
  - **Coral palette (`AppPalette.CORAL` — Red, Single, and White launcher icons):** A young woman with a blonde bob and dark roots, silver hair clips, burgundy and charcoal-black outfits, and silver accessories.
- **Proportions & Mood:** Expressive, relaxed, modern poses — never copy-pasted standing poses — tailored to every onboarding and empty-state screen.
- **Background:** 100% transparent alpha WebP (`app/src/main/assets/illustrations/<name>.webp` and `<name>_dark.webp` for Blue; `app/src/main/assets/illustrations/coral/<name>.webp` and `<name>_dark.webp` for Coral; `448×596` px 3:4 portrait for standing poses and `448×448` px square for seated/lying poses, ~5% margin) so every illustration adapts to both Light (`#FFFFFF` / `#F0F4F9`) and Dark (`#131314` / `#1E1F20`) Material 3 surfaces.
- **Typography rule:** Illustrations never contain baked-in text, letters, or numbers so they work identically in English (LTR) and Persian (RTL).

## 2. Palette Mapping (Character + GM3 Prop Tokens)

Props and UI accents use the static Material 3 palette defined in `commons/src/main/res/values/colors.xml` and `DESIGN.md`:

| Role | Hex | Usage in Blue Illustrations |
| --- | --- | --- |
| Primary Cobalt | `#0B57D0` | Smartphones, paper airplanes, jacket/knit accents, sneakers |
| Primary Container Sky | `#D3E3FD` | Speech bubbles, calendar cards, archive boxes, speech-cloud, lounge pouf, spam aura |
| Secondary Container Cyan | `#C2E7FF` | Wispy motion trails, sparkles, contact card |
| Tertiary Container Mint | `#C4EED0` | Shields, magnifying glasses, padlocks, clocks, stars, bells, sprouts |
| Indigo, Ivory & Citrus Accent | `#1B2F66` / `#F5EFE2` / `#F58A1F` | Blue mascot wardrobe, sneakers, and signature orange-slice/flower accent |
| Muted Coral-Red | `#B3261E` | Spam/ad envelopes and muted notification bells only |

### Two independent character sets

`AppPalette.BLUE` (`illustrations/`) and `AppPalette.CORAL` (`illustrations/coral/`) are maintained as independent character sets. In the Coral set, props use crimson, blush, and amber (with a gold aura in `onboarding_spam` so it stays apart from the red spam envelopes). `tools/export_coral_illustrations.py` is kept only for recoloring blue-propped source files belonging to the coral character (`--source-dir <dir> <name…>`); never run it against the blue character folder.

### One body size

Standing poses use a taller 3:4 portrait canvas (`448×596` px, ~6.7-head natural adult proportions) while seated and lying poses use the `448×448` px square canvas, so full-body standing figures are never compressed into chibi proportions. Because the figure still fills each canvas at a different pixel size (sitting or lying she is drawn up to 21% larger than standing), `AfshIllustration.characterScale` records that ratio and `AfshIllustrationImage` divides by it so her head and body stay one consistent scale across every screen, while standing screens naturally take more vertical space (capped at 45% of viewport height on short screens). For a new drawing, measure her face (brow to chin) against `onboarding_welcome` and set `characterScale` to the ratio; `drawnHeight` is the height of the drawing in the file, without its margin. Do not compare the height of the whole figure; it changes with the pose. `IllustrationChecks` fails if the numbers do not match the file (for either palette or theme), or if the drawing is wider or taller than the shared slot.

## 3. Character Cast & Screen Catalog

All illustrations are owned by `ui/components/AfshIllustration.kt` (`enum class AfshIllustration`).

| Enum Entry | Asset File (`+ _dark`) | Screen(s) | Visual Story (Blue Mascot; Coral keeps the burgundy/blonde cast) |
| --- | --- | --- | --- |
| `OnboardingWelcome` | `onboarding_welcome.webp` | `FirstRunScreen` (Slide 1) | Stepping forward in a cropped royal-cobalt leather moto jacket, ivory ribbed top, navy wide-leg trousers, and cobalt sneakers while lifting her cobalt phone amid floating sky-blue and mint speech bubbles. |
| `OnboardingPrivacy` | `onboarding_privacy.webp` | `FirstRunScreen` (Slide 2) | Seated casually with one knee raised in a cropped matte-charcoal leather jacket over a periwinkle ribbed knit top and indigo wide-leg jeans, cradling a glowing cobalt smartphone beneath a crossed-out sky-blue cloud and a glowing mint padlock. |
| `OnboardingSpam` | `onboarding_spam.webp` | `FirstRunScreen` (Slide 3), `SpamScreen` (Empty) | Sitting cross-legged in an off-the-shoulder navy-and-sky striped ribbed knit sweater with eyes peacefully closed, a wireless earbud, and a glass of amber tea inside a protective sky-blue bubble while tiny coral-red spam envelopes and bells bounce harmlessly outside. |
| `OnboardingCalendar` | `onboarding_calendar.webp` | `FirstRunScreen` (Slide 4) | Seated on a sky-blue floor pouf in a cropped vintage denim jacket, ivory ribbed crop tank, and charcoal wide-leg jeans with half-up curls, reaching up to tap a blank minimalist calendar card and mint clock as a cobalt paper airplane launches upward. |
| `OnboardingPermissions` | `onboarding_permissions_alt.webp` | `FirstRunScreen` (Step 2: Permissions) | Standing in a tailored cropped steel-blue blazer over an ivory top and navy wide-leg trousers, gesturing warmly toward a floating sky-blue contacts card beside a glowing mint notification bell. |
| `EmptyInbox` | `empty_inbox.webp` | `InboxScreen` (`All` empty) | Lounging right-facing on a soft sky-blue speech-bubble cloud in a periwinkle cable-knit sweater beside a steaming glass mug of tea as a cobalt paper airplane glides overhead. |
| `EmptySearch` | `empty_search_alt.webp` | `SearchScreen` (No matches), `ForwardScreen` | Wearing a high curly bun, round glasses, a cropped vintage denim jacket over an ivory crop tank, charcoal wide-leg trousers, and a plain cream tote bag while peering through a mint-green magnifying glass surrounded by floating sky-blue speech bubbles. |
| `EmptyArchive` | `empty_archive.webp` | `ArchiveScreen` (Empty) | Standing beside two stacked sky-blue archive boxes in a cropped periwinkle ribbed cardigan over an ivory crop tee and charcoal wide-leg denim while balancing a glowing mint star above her upturned palm. |
| `EmptyStarred` | `empty_starred.webp` | `StarredScreen` (Empty) | Standing in her cropped royal-cobalt moto jacket, warmly cradling a glowing mint star above both upturned hands surrounded by floating sky-blue speech bubbles. |
| `EmptyUnread` | `empty_unread.webp` | `InboxScreen` (`Unread` empty) | Sitting relaxed in an off-the-shoulder cobalt ribbed knit sweater and navy pleated mini skirt beside a steaming glass of tea, a tiny citrus accent, and a mint sprout while launching a cobalt paper airplane beneath a scalloped mint double-checkmark badge. |

## 4. Reproducible Generation Guidelines

When adding a new screen illustration, match the active palette's `onboarding_welcome` as the visual style and character reference:

> **Blue Mascot Style Lock Prefix:**
> *"Match the EXACT soft matte-gouache illustration style, character design (same curly-haired brunette young woman with dark espresso curls, feathered dark brows, warm almond brown eyes, royal-cobalt/indigo/ivory wardrobe, cobalt high-top sneakers, pearl choker, silver rings, miniature orange-slice earrings, and tiny orange daisy in her hair), subtle grain shading, GM3 prop palette (cobalt blue `#0B57D0`, soft sky blue `#D3E3FD`, pale cyan `#C2E7FF`, mint green `#C4EED0`), and floating wispy trails and diamond sparkles. Export with clean transparent background, no text, no letters, no numbers, no watermark."*

## 5. Exporting & Installing Assets

1. Export each illustration with a clean transparent alpha background (`448×596` px 3:4 portrait for standing poses, `448×448` px for seated/lying poses, ~5% transparent margin) as lossy WebP (`quality = 86`, `method = 6`), in both light (`<name>.webp`) and dark-surface-tuned (`<name>_dark.webp`) variants.
2. Place Blue-palette `.webp` files in `app/src/main/assets/illustrations/` and Coral-palette `.webp` files in `app/src/main/assets/illustrations/coral/`:
   - `onboarding_welcome.webp` / `onboarding_welcome_dark.webp`
   - `onboarding_privacy.webp` / `onboarding_privacy_dark.webp`
   - `onboarding_spam.webp` / `onboarding_spam_dark.webp`
   - `onboarding_calendar.webp` / `onboarding_calendar_dark.webp`
   - `onboarding_permissions_alt.webp` / `onboarding_permissions_alt_dark.webp`
   - `empty_inbox.webp` / `empty_inbox_dark.webp`
   - `empty_search_alt.webp` / `empty_search_alt_dark.webp`
   - `empty_archive.webp` / `empty_archive_dark.webp`
   - `empty_starred.webp` / `empty_starred_dark.webp`
   - `empty_unread.webp` / `empty_unread_dark.webp`
3. Verify `characterScale` and `drawnHeight` in `AfshIllustration.kt` so `IllustrationChecks` passes for both palettes and themes (section 2).
4. `AfshIllustrationImage` loads each `.webp` once off the main thread through an in-memory `LruCache` and gracefully falls back to a Material 3 icon medallion if an asset file is absent (e.g. in Compose previews).
