# AFSH Messages — Official Illustration & Character System

This document locks the official editorial illustration language for **AFSH Messages** (`com.afsh.messages`), including character design principles, palette mapping, screen usage, and reproducible generation prompts.

## 1. Visual Language (Locked)

- **Art Style:** Lineless soft matte-gouache editorial illustration (inspired by Google Messages / Pixel Material 3 Expressive).
- **Linework:** **No black ink outlines.** Forms are defined purely by soft tonal shifts, gentle airbrushed/risograph grain shading, and crisp silhouette edges.
- **Proportions & Mood:** Warm, modern, human characters with expressive, dynamic poses — never copy-pasted standing poses — paired with serene object-focused spot illustrations where a calmer empty state fits better.
- **Background:** 100% transparent alpha WebP (`app/src/main/assets/illustrations/<name>.webp`, 448×448 px) so every illustration adapts cleanly to both Light (`#FFFFFF` / `#F0F4F9`) and Dark (`#131314` / `#1E1F20`) Material 3 surfaces.
- **Typography rule:** Illustrations never contain baked-in text, letters, or numbers so they work identically in English (LTR) and Persian (RTL).

## 2. Palette Mapping (GM3 Tokens)

Every character and prop uses the static Material 3 palette defined in `commons/src/main/res/values/colors.xml` and `DESIGN.md`:

| Role | Hex | Usage in Illustrations |
| --- | --- | --- |
| Primary Cobalt | `#0B57D0` | Sweaters, trousers, smartphones, mugs, paper airplanes |
| Primary Container Sky | `#D3E3FD` | Speech bubbles, soft sweaters, calendar cards, aura glow |
| Secondary Container Cyan | `#C2E7FF` | Cardigans, wispy motion ribbons, translucent shields |
| Tertiary Container Mint | `#C4EED0` | Shields, magnifying glasses, padlocks, stars, sprouts, badges |
| Deep Charcoal-Navy | `#1F2937` | Hair, trousers, sneakers, subtle facial features |
| Muted Coral-Red | `#B3261E` | Spam/ad envelopes and muted notification bells only |

## 3. Character Cast & Screen Catalog

All illustrations are owned by `ui/components/AfshIllustration.kt` (`enum class AfshIllustration`).

| Enum Entry | Asset File | Screen(s) | Visual Story |
| --- | --- | --- | --- |
| `OnboardingWelcome` | `onboarding_welcome.webp` | `FirstRunScreen` (Slide 1) | Young woman in an oversized cobalt knit sweater holding her phone surrounded by floating sky-blue and mint speech bubbles. |
| `OnboardingSpam` | `onboarding_spam.webp` | `FirstRunScreen` (Slide 2), `SpamScreen` (Empty) | Curly-haired young woman wearing white wireless earbuds, eyes peacefully closed in calm focus inside a luminous sky-blue aura while tiny coral-red spam envelopes and bells bounce harmlessly outside. |
| `OnboardingCalendar` | `onboarding_calendar.webp` | `FirstRunScreen` (Slide 3) | Clean-shaven young man lounging sideways on a geometric cushion, reaching up to tap a floating minimalist calendar card and mint clock as a cobalt paper airplane launches upward. |
| `OnboardingPrivacy` | `onboarding_privacy.webp` | `FirstRunScreen` (Slide 4) | Young woman with a high ponytail kneeling/sitting comfortably while holding her cobalt smartphone beneath a glowing translucent mint padlock and crossed-out cloud icon. |
| `EmptySearch` | `empty_search.webp` | `SearchScreen` (No matches) | Curious young woman with a messy bun and round glasses leaning dynamically forward while peering through a large mint-green magnifying glass. |
| `EmptyArchive` | `empty_archive.webp` | `ArchiveScreen` (Empty), `StarredScreen` (Empty) | Friendly young woman with a high bun wearing a pale-cyan sweater, holding a sky-blue archive box with a glowing mint star and floating speech bubbles. |
| `EmptyUnread` | `empty_unread.webp` | `InboxScreen` (`Unread` empty) | Minimalist object spot illustration: cozy cobalt-blue ceramic mug with soft steam, folded sky-blue paper airplane, tiny mint sprout, and a glowing scalloped mint double-checkmark badge floating calmly above. |

## 4. Reproducible Generation Prompts

When adding a new screen illustration (for example, `RecycleBin` or `AppLock`), use `onboarding_welcome` as the visual style reference and follow this base prompt formula:

> **Style Lock Prefix:**
> *"Match the EXACT lineless soft matte-gouache illustration style, gentle airbrushed grain shading, color palette (cobalt blue `#0B57D0`, soft sky blue `#D3E3FD`, pale cyan `#C2E7FF`, mint green `#C4EED0`, charcoal-navy `#1F2937`), and floating wispy trails and diamond sparkles — NO black ink outlines at all. Isolated on a solid pure white (`#FFFFFF`) background, no text, no letters, no numbers, no watermark."*

### Individual Prompts

1. **`onboarding_welcome` (Style Anchor):**
   *"Distinctive modern editorial character illustration in the artistic style of Google Messages and Google Pixel Material 3 Expressive onboarding art: a stylish young woman with expressive stylized proportions (sleek elongated silhouette, chic oversized cobalt blue `#0B57D0` knit sweater, flowing dark hair, confident joyful pose) standing playfully while holding her phone as sculptural glowing sky-blue (`#D3E3FD`) and mint-green (`#C4EED0`) speech bubbles float gracefully around her. Tactile matte gouache and subtle risograph grain texture, lineless soft shading, isolated on pure white (`#FFFFFF`), no text."*

2. **`onboarding_spam`:**
   *"Style Lock Prefix + Use a completely different dynamic pose and character: a stylish young woman with curly dark hair in a calm three-quarter sitting pose, wearing sleek white wireless earbuds, eyes peacefully closed with a serene smile, wearing an oversized soft mint-green (`#C4EED0`) sweater over a cobalt blue (`#0B57D0`) top. Around her is a gentle glowing translucent sky-blue calm aura that effortlessly bounces away tiny muted coral-red (`#B3261E`) spam envelopes and tiny red notification bells floating harmlessly outside."*

3. **`onboarding_calendar`:**
   *"Style Lock Prefix + Clean-shaven young man with stylish short dark hair wearing a soft sky-blue (`#D3E3FD`) knit sweater and cobalt blue trousers, sitting casually sideways on a floating geometric cushion while reaching up playfully to tap a glowing translucent minimalist calendar card and tiny mint-green clock as a sleek blue paper airplane launches smoothly upward with wispy trails."*

4. **`onboarding_privacy`:**
   *"Style Lock Prefix + Warm, confident young woman with dark hair in a sleek high ponytail, wearing a pale cyan (`#C2E7FF`) oversized cardigan and dark navy trousers, kneeling/sitting comfortably while gently holding a glowing cobalt blue (`#0B57D0`) smartphone protected by a floating luminous translucent mint-green padlock and a soft tiny cloud-off symbol drifting peacefully above."*

5. **`empty_search`:**
   *"Style Lock Prefix + Curious young woman with a messy bun, round glasses, oversized sky-blue turtleneck, and wide cobalt blue trousers leaning dynamically forward while peering enthusiastically through a large sculptural mint-green magnifying glass surrounded by floating sky-blue speech bubbles and sparkles."*

6. **`empty_archive`:**
   *"Style Lock Prefix + Warm, friendly young woman with her dark hair tied up in a high messy bun, wearing a cozy pale-cyan (`#C2E7FF`) knit sweater and cobalt-blue (`#0B57D0`) trousers, holding a neat soft sky-blue archive box with a glowing mint-green star and floating tiny blue speech bubbles."*

7. **`empty_unread`:**
   *"Style Lock Prefix + NO human character. Serene minimalist 'all caught up' spot illustration: a cozy cobalt-blue ceramic coffee mug with soft rising steam, a neatly folded glowing sky-blue paper airplane resting peacefully beside a small potted mint-green sprout, and a soft luminous scalloped mint-green and pale-cyan badge featuring a sleek double-checkmark floating calmly above with delicate wispy ribbons and sparkles."*

## 5. Exporting & Installing Assets

1. Export each illustration with a flood-filled transparent alpha background (448×448 px, 5% transparent margin) as lossy WebP (`quality = 86`, `method = 6`).
2. Place the `.webp` files in `app/src/main/assets/illustrations/`:
   - `onboarding_welcome.webp`
   - `onboarding_spam.webp`
   - `onboarding_calendar.webp`
   - `onboarding_privacy.webp`
   - `empty_search.webp`
   - `empty_archive.webp`
   - `empty_unread.webp`
3. `AfshIllustrationImage` loads each `.webp` once off the main thread through an in-memory `LruCache` and gracefully falls back to a Material 3 icon medallion if an asset file is absent (e.g. in Compose previews).
