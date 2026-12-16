# Jar theme: Mid-Century Glass

The owner picked this theme on 2026-12-13. The source of truth is the design canvas "Jar — theme and screens" (https://claude.ai/artifact/Xxwz2M7Te4A6uP7SCSwo3e), on its Foundations board. In Compose these values become `JarTheme` (`ui/theme/`).

## Colour

| Role | Light | Dark |
|---|---|---|
| ground | `#F1E8D6` | `#1E1915` |
| paper (notes, inputs) | `#FFF8EC` | `#2A231E` |
| ink | `#2B2420` | `#F3EAD8` |
| ink muted | `#5E5249` | `#BFB2A0` |
| teal (shapes, icons, fills) | `#2F7F7A` | `#4FA39D` |
| teal text (links, confirmations) | `#1F5C58` | `#4FA39D` |
| mustard (sun shape) | `#E3A83B` | `#E8B451` |
| terracotta | `#D9643A` | `#E07A52` |
| terracotta text (status lines; terracotta is for shapes only) | `#B5492A` | `#E07A52` |
| olive | `#8A8F4A` | `#A3A862` |

The primary button is ink on the ground with paper-coloured text. Every screen has one primary button, full width, 58 dp tall, at the bottom.

Each jar kind has its own colour:

| Kind | Colour |
|---|---|
| Beauty | `#D9643A` |
| Worries | `#4F6D8A` |
| Firsts | `#8C5A3C` |
| Lessons | `#8A8F4A` |
| Letters | `#D98C8C` |
| Songs | `#2F7F7A` |
| Places | `#9DB39A` |
| Out of context | `#E3A83B` |

Status always pairs a word with a mark ("Filled this week ✓"); colour is never the only signal. Measured contrast:

| Pair | Ratio |
|---|---|
| ink on ground | 12.5:1 |
| muted ink on ground | 6.2:1 |
| teal text on ground | 6.3:1 |
| dark-theme muted | 8.4:1 |
| dark-theme teal | 5.9:1 |

Plain teal `#2F7F7A` on cream is only 3.9:1, so it is never used for text in the light theme.

## Type

- **Jost** for everything:
  - display 34/500
  - title 20/500
  - body 15/400
  - label 12/600 in capitals, with +0.22em tracking
  - numbers semibold and tabular
- **Instrument Serif italic** for one accent word per heading ("Something *beautiful*").
- **Caveat 500**, 25 sp on a 32 sp line, only for note text on paper.
- Bundle all three as font resources. Nothing is downloaded at runtime.

## Glass

A pane frosts only when a coloured shape sits behind it, so panes are placed over a shape where there is one (a sun circle, a boomerang blob, a half-circle arch, a starburst). Words never sit on a shape, at any text size: most screens have one sun cut by the top right corner, which goes up with the page; on sign-in and opening night the shapes stay behind the jar.

- Fill: a 135° gradient, white at 66% opacity to white at 20%.
- Edge: 1 dp of white at 75%, plus a 1 dp inner highlight along the top.
- Shadow: 0/14/34 in ink at 13%.
- Blur: 26 with saturation 170% on Android 12 and later (`RenderEffect`). On older devices, or when the system's reduce-transparency setting is on, use a solid paper fill instead.
- Radius: pane 24, card 26, pill fully rounded.

## Jar art

The `RealJar` component has:

- glass with thickness and reflections, and a heavier base
- a ribbed brass lid
- twine and a tag
- folded or rolled paper notes with creases and shadows, clipped to the jar body

The fill level is 0–1 across 27 preset slots. It is drawn as a Compose `Canvas` port of `RealJar.dc.html`.

## Motion

| Principle | Where it appears |
|---|---|
| Anticipation | The note lifts 4 dp before it drops |
| Arcs | It falls on a curve into the jar |
| Squash and stretch | It squashes 6% on landing, then settles |
| Follow-through | The jar wobbles 2° and the tag swings |
| Slow in and out | Every curve is eased; nothing is linear |
| Staging | One thing moves at a time |
| Timing | Taps respond within 120 ms; UI moves finish within 300 ms |
| Exaggeration | Only for the seal and on opening day (notes unfold) |
| Reduce motion | Everything jumps straight to its resting state |

## UX laws

| Law | How it applies |
|---|---|
| Fitts | The drop button is big and within thumb reach |
| Hick | 8 jar kinds and 3 ways to share, no more |
| Miller | Circle home groups jars into sections of up to 7 |
| Doherty | A note saves on the phone at once and uploads later |
| Postel | Invite codes accept spaces and lower case |
| Jakob | Lists, cards and sheets behave like any other phone app |
| Frequency | The weekly drop is quick; the twice-a-year opening is the show |

## Screens on the canvas

- Foundations
- Sign in
- Circle home
- Start a new jar (just me, the whole circle or a duo)
- Duo invite
- Sealed jar
- Write a note: Beauty, Songs, Places
- Opening day: reading a shared note (Release 2)
