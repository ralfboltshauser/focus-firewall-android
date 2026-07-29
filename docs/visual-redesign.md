# Focus Firewall 3.0 — visual direction

## Research basis

The redesign was grounded in both current platform guidance and direct visual inspection:

- Apple’s dark-mode guidance treats contrast and hierarchy as functional requirements, not decoration. Custom text/background combinations should reach at least 4.5:1, with 7:1 preferred where practical.
- Android accessibility guidance reinforces readable contrast, scalable type, and comfortable touch targets.
- Dime’s night theme demonstrates that a nearly black canvas can remain legible by using typography, spacing, grouping, and only small semantic color accents rather than a stack of bright cards.
- Opal gives one behavioral metric a dominant place and pushes detail into a secondary layer.
- ScreenZen and ClearSpace make the interruption itself calm and low-stimulation instead of turning it into another attention-grabbing reward.

Downloaded references and a contact sheet live in `docs/design-inspiration/`. They are research references only and are not shipped in the APK.

Primary references:

- https://developer.apple.com/design/human-interface-guidelines/dark-mode
- https://developer.android.com/design/ui/mobile/guides/layout-and-content/accessibility
- https://github.com/rafsoh/dimeApp
- https://apps.apple.com/us/app/dime-budget-expense-tracker/id1635280255
- https://apps.apple.com/us/app/screenzen-screen-time-control/id1541027222
- https://www.opal.so/

## Directions considered

### 1. Signal Console

A technical security aesthetic: monospaced telemetry, strict grid, many small status labels, and diagnostic detail.

Strength: distinctive and credible.

Rejected because: it makes attention protection feel like system administration and asks the user to parse too much.

### 2. Soft Obsidian

Floating translucent cards, gradients, blurred glass, soft glows, and spatial animation.

Strength: immediately recognizable as contemporary.

Rejected because: it is increasingly generic, can compromise contrast, and adds stimulation to a product whose purpose is quiet.

### 3. Quiet Monolith — selected

A near-black field, oversized editorial status, thin structural lines, tactile dark surfaces, and a single mint signal used only for protection and selected state.

Why it won:

- It answers “Am I protected?” before anything else.
- It feels intentionally designed without copying iOS chrome or default Android components.
- It makes white space useful by reducing cognitive load.
- Semantic color remains trustworthy: mint means protected/selected, amber means temporarily open, grey means offline.
- It lets the interruption flow feel calm rather than punitive or celebratory.

## Product and flow hierarchy

1. **Protection status**
   - Persistent wordmark and compact status pill.
   - Oversized calm headline.
   - Custom shield/orbit visualization.
   - Exactly one primary action.

2. **Today**
   - One dominant estimate: reclaimed attention.
   - Three quiet supporting numbers separated by hairlines.

3. **Protected time**
   - Seven-day chart.
   - Shield progress based only on protected time.
   - Methodology opens in a dedicated bottom sheet rather than competing with the dashboard.

4. **Commitment**
   - Focus lock is secondary to the everyday protection state.
   - Setup uses two binary choices, an immediate consequence preview, and explicit boundaries.

5. **Temporary opening**
   - A bottom sheet makes the deliberate hold feel like crossing a threshold.
   - Continuous progress is visible.
   - Release resets immediately.
   - The copy states the 15-minute automatic return before the hold begins.

6. **Blocked interruption**
   - Confirms that no traffic was sent.
   - Offers a ten-second breathing reset.
   - The dominant action returns to the user’s prior intention.
   - No points, confetti, guilt, or escalating red warning treatment.

## Visual system

- Canvas: `#070908`
- Surface: `#0F1210`
- Raised surface: `#141815`
- Primary text: `#F4F6F2`
- Secondary text: `#979E98`
- Structural line: `#282E29`
- Protected/selected: `#85EBAD`
- Protected tint: `#153221`
- Temporary opening: `#F2C874`
- Corners: 16–26dp, with large radii reserved for major controls and sheets
- Touch targets: 46–56dp
- Type: native sans, differentiated by scale, weight, tracking, and line height rather than ornamental font mixing

## Screenshot QA

The real Samsung device was checked at 1080×2340 pixels with Android density overridden to 420dpi. The inspected states were:

- offline dashboard
- protected dashboard
- analytics and commitment lower dashboard
- temporary-unlock hold sheet
- focus-lock setup sheet
- stats-methodology sheet
- blocked YouTube interruption

The first screenshot pass led to two refinements:

- small metric boxes became open metrics separated by hairlines
- the blocked-state glyph was replaced with the same custom shield language used on the dashboard
