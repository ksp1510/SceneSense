# SceneSense UI Design Guide (provisional)

**Status:** Provisional, created in Phase 1 because no UI design system existed. (The document previously called the "Design Guide", [CREATIVE-INTENT-BALANCED.md](CREATIVE-INTENT-BALANCED.md), specifies the Balanced creative intent, not visual design.) Replace or confirm these rules before Phase 2 builds the Scene Analyzer.

## Principles

1. **A photography tool, not a chatbot.** Settings, values and scene facts are laid out like instrument readouts. Explanations sit beside them, not in a chat stream.
2. **Dark by default, and only dark for now.** A neutral near-black keeps the camera preview and any photographs looking as they are. Accent colour is used sparingly.
3. **Honest states.** Estimates are labelled as estimates. Unfinished features say which phase delivers them. Errors say what happened and what to do.
4. **Mobile first.** Primary actions sit within thumb reach. Tap targets are at least 44 × 44 px. Safe-area insets are respected.

## Tokens

Defined as CSS variables in `frontend/src/app/globals.css` and exposed to Tailwind as `bg-background`, `text-primary` and so on. All colours are OKLCH.

| Token | Value | Use |
|---|---|---|
| `--background` | `oklch(0.155 0.004 260)` | Page |
| `--card` | `oklch(0.2 0.005 260)` | Raised surfaces |
| `--foreground` | `oklch(0.94 0.003 260)` | Body text |
| `--muted-foreground` | `oklch(0.72 0.006 260)` | Secondary text |
| `--primary` | `oklch(0.8 0.15 75)` (amber) | Primary actions, active navigation, focus |
| `--primary-foreground` | `oklch(0.2 0.02 75)` | Text on amber |
| `--destructive` | `oklch(0.7 0.19 25)` | Errors |
| `--border` / `--input` | white at 11% / 16% | Hairlines, field outlines |
| `--radius` | `0.625rem` | Base corner radius |

Amber was chosen because it reads as an "active / in focus" signal in camera interfaces. Use it only for the primary action on a screen, the active navigation item, focus rings and small status labels.

## Typography

- Geist Sans for the interface; Geist Mono for numeric readouts (from Phase 5: f-numbers, shutter speeds, ISO).
- Page titles `text-2xl font-semibold tracking-tight`; section labels `text-sm font-medium`; body `text-sm`.

## Layout

- **Phones:** content column with `px-4`. A fixed bottom tab bar with five destinations: Home, Analyze, Learn, History, Profile.
- **md and up:** a 224 px side rail and a content column of at most 768 px.
- **Scene Analyzer:** while the camera is live, it is a full-screen black view covering the tab bar.
  - Top: Close on the left, the "Camera on" indicator in the centre, the grid toggle on the right.
  - Bottom, within thumb reach: flashlight on the left (only where supported), a 72 px capture button in the centre, switch camera on the right (only where supported).
  - Camera controls are 48 px round buttons on `black/60`. A toggled control shows `aria-pressed` and turns amber.
  - The preview is never cropped: what you see, including the grid, is what is captured.

- **Captured frame:** the frame, its size, then the optional description and Analyze scene (the screen's primary action), a line saying where the frame goes, and Retake / Discard. While analysing, the form is replaced by a status with Cancel; after a failure, by the error with Try again where it can help.
- **Scene analysis results:** heading (focused on arrival), an unusable-frame warning if any, then a thumbnail with the scene category. Facts sit in cards with readouts (label above, Geist Mono value) and a confidence badge: amber "Confident", grey "Likely", red "Uncertain". Then challenges as amber chips, and four lists: composition, what the AI saw, what it assumed, what it couldn't tell. Camera settings show as a `PhasePlaceholder` until Phase 5.

- **Equipment (Phase 4 step 3):**
  - **Add equipment** (`/equipment/new`; `?welcome=1` after registration, with a Skip link): Camera first, a choice between the catalogue and the user's own camera and lens. Catalogue: Manufacturer and Type selects, a model search, then bodies as radio rows with a Verified (amber) or Unverified (red) badge; the chosen body's sources as links. Lenses that fit as checkbox rows with badges, a crop-mode note, and sources once chosen; a compact's built-in lens is stated, not chosen. "Add a lens that isn't listed" opens a lens form inline. An empty list says entries appear once checked against the manufacturer's documents, and the "Not listed? Enter your own camera and lens" button is always there. Then the kit's name and Save.
  - **Profile → My equipment:** a card per kit: name, Default marker, camera and lenses each with where their values come from, a warning when a part isn't available here; Edit, Make default, Delete. Delete asks inline, naming the kit, with "Delete permanently" and "Keep it".
  - **Results screen:** an "Your equipment" select grouped by kit (camera with lens), "On this device" and generic profiles, with a line under it saying where the camera's and lens's values come from, and "Manage my equipment".
  - **Manufacturer names (step 4):** on a setting card, under the value, "On your camera: Av" (the name in Geist Mono), a "Source" link, and a red "Unverified name" badge while the name is unverified. Only for a catalogue camera; nothing for generic or user-entered gear.
  - **Moving browser gear:** an amber-bordered card on Home and Profile with "Save to my account" and "Not now".
  - **Home:** an "Add your camera" card while the account has no kits.

## Components

- **Primitives:** shadcn/ui (`base-nova` style, Base UI primitives) in `components/ui`. Add more with `npx shadcn add <name>`. Do not edit generated primitives for one-off styling; wrap them instead.
- **Forms:** `FormField` (label, input, `aria-invalid`, `aria-describedby`, error with `role="alert"`) and `FormAlert` for form-level errors.
- **`PhasePlaceholder`:** the only way to show an unbuilt feature.
- **`FullScreenStatus`:** loading, unreachable and redirect states.

## Accessibility

- Text and interactive colours meet WCAG 2.2 AA on the surfaces where they are used.
- Every input has a visible label. Errors are announced (`role="alert"`) and linked with `aria-describedby`.
- Icons are `aria-hidden`, with a text label beside them.
- The active navigation item has `aria-current="page"`.
- Animation respects `prefers-reduced-motion` (`motion-safe:`).

## Open questions

- Brand mark and app icons. The manifest currently uses the favicon only.
- Whether to offer a light theme for outdoor daylight use. Dark interfaces can be hard to read in direct sun, which matters for a field tool. Evaluate during Phase 2 device testing.
