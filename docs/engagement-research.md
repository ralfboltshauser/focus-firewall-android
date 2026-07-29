# Engagement research for Focus Firewall 2.3

Date: 2026-07-29

## Product patterns reviewed

- **one sec** inserts friction before a distracting action and shows recent opening attempts. Its
  PNAS field experiment reported fewer attempted and actual openings, supporting feedback at the
  point of interruption rather than a passive report hidden elsewhere.
  - https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409/
  - https://www.mmi.ifi.lmu.de/pubdb/publications/pub/haliburton2024chi/haliburton2024chi.pdf
- **Forest** turns completed focus time into a visible forest, then supports the metaphor with
  time-series analytics and optional challenges. The durable visual record is the reward.
  - https://www.forestapp.cc/
- **Freedom** exposes session history, accomplishments, and weekly time saved. Its history can be
  disabled, which is a useful reminder that behavior data should stay legible and user-controlled.
  - https://support.freedom.to/en/articles/2273960-freedom-session-history
- **Opal** combines a top-level score with focus-time milestones and deliberately celebratory
  presentation instead of punitive system-style screen-time warnings.
  - https://www.opal.so/blog/new-milestones-available-today
  - https://account.opal.so/sign-out
- **Duolingo** makes continuity visible through streaks, but its own experiments also show that
  flexibility reduces discouragement and can improve return behavior.
  - https://blog.duolingo.com/how-duolingo-streak-builds-habit/
  - https://blog.duolingo.com/how-streaks-keep-duolingo-learners-committed-to-their-language-goals/

## First-principles constraints

1. One attempted page can create many DNS requests. Raw requests must not be labeled as human
   choices.
2. The app cannot know the counterfactual scroll duration. “Time saved” must remain an estimate with
   its assumption visible.
3. Rewarding blocks creates a perverse incentive to test blocked sites. Progress rewards must derive
   from protected time.
4. A shame-heavy streak can turn one missed day into abandonment. The shield streak therefore
   remains alive through the current unfinished day and is presented as context, not a threat.
5. No hostname-level history is required for useful feedback. Aggregates preserve the existing
   on-device privacy boundary.

## Implemented synthesis

- **Attention Ledger:** a positive summary rather than a warning dashboard.
- **Exact DNS blocks:** technically accurate packet count.
- **Detours:** one human-scale event per service per 20-second window.
- **Reclaimed-time estimate:** five minutes per detour, labeled with `~` and explained in place.
- **Seven-day shield chart:** protected-time trend, inspired by focus-session histories and Forest's
  visible accumulation.
- **Shield streak:** consecutive days with at least 30 protected minutes; today cannot break it
  before the day ends.
- **Shield level:** one level per 24 protected hours, independent of block attempts.
- **Playful copy:** a moat/castle metaphor adds warmth without coins, leaderboards, loss aversion, or
  social comparison.
