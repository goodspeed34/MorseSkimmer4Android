# Morse Skimmer for Android

Morse Skimmer for Android is a receive-only CW decoder. It is a sibling of [Morse Skimmer](https://github.com/goodspeed34/morseskimmer) and uses [libmorsedec](https://github.com/goodspeed34/libmorsedec) to discover and track CW carriers and decode Morse code.

## Screen and interaction

- Follow the device orientation by default. Use the [DroidRTTY reference screenshot](docs/droidrtty-reference.png) as a guide to the layout and relative emphasis of each section.
- Arrange the screen from top to bottom as a compact info bar, a large decoded text pane, and a spectrum/waterfall with a frequency scale.
- Show the selected CW audio frequency in the info bar. Indicate the same selection on the spectrum/waterfall.
- Tapping the spectrum or waterfall selects a frequency and shows its decoded text, following the behavior of Morse Skimmer. Keep decoded text associated with its carrier so changing the selection switches the displayed transcript.
- Keep the interface focused on reception. Omit transmit controls, contact logging, and macros from the reference layout.

## Git workflow

- Track every project change in Git and commit it with a descriptive message.
