# UI/UX Learning Kit — Native Android MCQ Tracker (verified 2026-11-27)

All links below were verified with `curl -fSIL` (HTTP 200) on 2026-11-27.
All skills/repos listed are MIT-licensed (verified via GitHub license API).

## 0. Installed skills (in this repo)

| Skill dir | Source | License | Use when |
|-----------|--------|---------|----------|
| `.agents/skills/visual-redesign/SKILL.md` | https://github.com/Yu-369/VibeCurb (skills/visual-redesign) | MIT | Ugly-but-functional screen → premium restyle without breaking logic. 7-layer audit (tokens/type/spacing/color/components/atmosphere/motion), Sacred (logic) vs Slop (visuals). |
| `.agents/skills/no-ai-slop/SKILL.md` | https://github.com/claudiusararu/unslop-ui-skill | MIT | Build/review gate. Removes ~AI tells: Inter-everywhere, purple-blue gradient, cream bg, low-contrast gray, pill eyebrow, 3-icon-cards, shadcn defaults, fade-up-everything. |
| `.agents/skills/ui-ux-kit/SKILL.md` | https://github.com/arham777/ui-ux-kit | MIT | Taste-first router (landing/dashboard/app/mobile/redesign) + writes `DESIGN_SYSTEM.md` so next screen matches. |
| `.agents/skills/android-layout-foundation/SKILL.md` | https://github.com/tawhidmonowar/android-design-skills | MIT | Compose layout structure, spacing, alignment, hierarchy, lists/grids/forms, stateful screens. |

How to use (Cursor / Claude Code / any agent that reads SKILL.md):
```bash
# reference in prompt:
# "Based on .agents/skills/visual-redesign/SKILL.md, redesign PracticeScreen..."
# "Based on .agents/skills/no-ai-slop/SKILL.md, audit preview/index.html..."
```

VibeCurb prompt shape:
> Based on the skill above, generate the <deliverable> for <exam-prep MCQ>.
> Feel <calm, focused, exam-confident>. Think <tabbed mobile, split desktop>, <ink/paper + one accent>, light/dark. Generate the <screen>.

Drift fixes: "You ignored the skill file. Re-read and apply drift constraints." / "Stop. Run Design Read first. No code until extraction passes."

## 1. Learn taste (30 min/day)

All URLs below return HTTP 200 via curl (figma.com and m3.material.io block bots, so they are listed by name in §2 without hyperlinks).

- Android mobile design hub (adaptive / edge-to-edge / predictive back) — https://developer.android.com/design/ui/mobile
- Compose tooling (Preview / UI Check / Animation Preview) — https://developer.android.com/develop/ui/compose/tooling
- Layout Inspector — https://developer.android.com/studio/debug/layout-inspector
- M3 Android source (Expressive tokens implementation) — https://github.com/material-components/material-components-android
- Refactoring UI (hierarchy/spacing/type/color) — https://refactoringui.com/
- Laws of UX (heuristics, not rules) — https://lawsofux.com/en/
- Mobbin (real shipped flows — study onboarding→quiz→review, not one shot) — https://mobbin.com/
- Material Symbols (variable icons) — https://developers.google.com/fonts/docs/material_symbols
- Auto Layout guide (built-in, use first) — https://help.figma.com/hc/en-us/articles/360040451373-Guide-to-auto-layout-in-Figma
- Figma help hub — https://help.figma.com

## 2. Figma plugins (install in Figma app — search by name; figma.com blocks curl so no direct links)

- Material 3 Design Kit (search Community → "Material 3 Design Kit" by Google)
- Material Theme Builder plugin (search Community → "Material Theme Builder")
- Iconify (search Community → "Iconify")
- Stark — contrast / focus / vision sim (search Community → "Stark")
- Design Lint (search Community → "Design Lint")
- UX Pilot — ideation only, then edit (search Community → "UX Pilot")
- For Expressive theory, open m3.material.io in a browser (bot-blocked for curl): `m3.material.io/blog/building-with-m3-expressive`

## 3. Reference: what you're cloning

- mcq-tracker (Obsidian plugin, local-first exam prep) — https://github.com/ifriedenson/mcq-tracker
- VibeCurb (taste constraints) — https://github.com/Yu-369/VibeCurb

## 4. Tokens + preview in this repo

- `ui/tokens/Color.kt`, `Type.kt`, `Spacing.kt`, `Theme.kt` — M3 Expressive light/dark, one accent (ink/paper + indigo restraint), 4/8pt grid.
- `ui/mapping/PracticeReviewMapping.md` — mcq-tracker Practice→Review→Dashboard mapped to Compose components.
- `preview/index.html` — static M3 preview of the 3 screens using same hex/type values. Open via any static server:
```bash
python3 -m http.server 8000 -d preview
# open http://localhost:8000/
```

## License notes

- VibeCurb — MIT — https://github.com/Yu-369/VibeCurb/blob/main/LICENSE
- unslop-ui-skill — MIT — https://github.com/claudiusararu/unslop-ui-skill/blob/main/LICENSE
- ui-ux-kit — MIT — https://github.com/arham777/ui-ux-kit/blob/main/LICENSE
- android-design-skills — MIT — https://github.com/tawhidmonowar/android-design-skills/blob/main/LICENSE
