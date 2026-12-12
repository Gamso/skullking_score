# Skull King Score

[![CI](https://github.com/Gamso/skullking_score/actions/workflows/ci.yml/badge.svg)](https://github.com/Gamso/skullking_score/actions/workflows/ci.yml)
[![Coverage](https://codecov.io/gh/Gamso/skullking_score/graph/badge.svg)](https://codecov.io/gh/Gamso/skullking_score)
[![Release](https://img.shields.io/github/v/release/Gamso/skullking_score)](https://github.com/Gamso/skullking_score/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84)

An Android score pad for the **Skull King** card game. Enter each player's bid and the tricks they win, and the app
computes the points, bonuses included, for the chosen scoring mode. No more paper score sheet, no more mental
arithmetic at the end of each round.

No account, no ads, no tracking, and no network access at all: the app does not even ask for the Internet permission.
Your games stay on your phone.

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Home screen with a game in progress" />
  <img src="docs/screenshots/new-game.png" width="19%" alt="New game: players in table order and dealer" />
  <img src="docs/screenshots/bids.png" width="19%" alt="Bids of a round" />
  <img src="docs/screenshots/play.png" width="19%" alt="Round state: bids against tricks won, tricks and events" />
  <img src="docs/screenshots/trick-entry.png" width="19%" alt="Trick entry: winner, card and captured cards" />
</p>

## Download

The signed APK of every version is attached to the [releases](https://github.com/Gamso/skullking_score/releases/latest).

Android 8.0 or later. The interface is in English, French, German, Spanish, Italian and Portuguese, and follows the
language of the phone.

## How a game goes

One phone stays on the table, held by the "scribe".

1. **New game**: pick the players in seating order, draw or choose the first dealer, then the scoring mode, the
   custom rules if any, and whether you play with the 2026 expansion.
2. **Bids**: each player's bid, with one tap per player.
3. **Tricks**: for each trick, its winner, the winning card and the captured bonus cards. Loots and Davy Jones'
   Locker are attached to the trick they were played in.
4. **Scoreboard**: the points are computed as soon as the round is confirmed, and the dealer moves on to the next
   player.
5. **Podium**: at the end of the game, the final ranking, the curves of the game and images to share with the table.

A mistake? Undo the last trick, change the bids during the round, or correct any past round: the whole game is
recomputed.

## Features

**Rules**

- Base game: White Whale, Kraken, Loots, Tigress, every pirate, Harry the Giant's change of bid
- **2026 expansion**, turned on or off with one switch: First Mate, Mary Thorne, 7 / 8 / 0-14, Wild 15, Spotted Ray,
  Davy Jones' Locker, Walk the Plank, Last Salvo. At two players, the cards the rules remove are left out.
- Scoring modes: classic, Rascal, and Rascal + Cannonball (15 x N points)
- Custom rules: up to 3 saved sets, with or without the expansion. In each one, any official scoring rule point
  (glancing blow bonuses, missed bid penalty, each capture bonus, Loot, Rascal wager) can be turned off.
- 2 to 8 players (9 with the expansion), editable number of cards per round, extra rounds after the tenth

**During the game**

- Trick-by-trick entry (winner, card, captured cards) that fills in the results, with undo and redo
- Live events (Loot, Davy Jones' Locker) attached to their trick, in a log where they can be cancelled
- Consistency warnings that never block you (more tricks than cards, a card entered twice…)
- Dealer tracking: the table order is the list order, and the dealer moves on every round
- Scoreboard in three views: the ranking with the points of the last round, the table (tap a cell to see the
  calculation), and the curves of the score or of the rank of each player, round by round
- From the scoreboard menu: reopen the last round, change the scoring mode, the rules or the expansion (the rounds
  already played are recalculated), change the player order or the dealer
- Keeps the screen on while a game is in progress

**After the game**

- History with search and filters, expandable cards
- Statistics per player and scoring mode: records, trend chart, bid success by round size, favorite card,
  head-to-head between two players, filters by number of players, expansion and players present
- Card statistics: tricks won by card and pirate, bid success when a card wins, when cards win in a round, captured
  bonuses, Rascal wagers and Harry adjustments, Loots, Davy Jones' Locker, Kraken, expansion versus base game
- Sharing as images: podium, scoreboard, score curve, highlights, and per-player statistics

**Your data**

- Backup: JSON and CSV export, import that merges same-name profiles, optional automatic backup to a folder
- Player profiles that can be renamed or archived

**Everywhere**

- Light and dark theme, tablet and landscape layouts, TalkBack support
- Built-in help with search: card hierarchy, scoring, expansion and FAQ, aligned with the official rules
- Open source licenses of the components the app is built with (**Settings → About**), readable offline

<p align="center">
  <img src="docs/screenshots/scoreboard.png" width="19%" alt="Scoreboard ranking with the points of the last round" />
  <img src="docs/screenshots/score-curve.png" width="19%" alt="Score curve of a game" />
  <img src="docs/screenshots/ranking-curve.png" width="19%" alt="Ranking curve of a game, with the rank changes of a round" />
  <img src="docs/screenshots/podium.png" width="19%" alt="Podium at the end of a game" />
  <img src="docs/screenshots/history.png" width="19%" alt="History with an expanded game" />
</p>

<p align="center">
  <img src="docs/screenshots/statistics.png" width="19%" alt="Player statistics" />
  <img src="docs/screenshots/card-statistics.png" width="19%" alt="Card statistics" />
  <img src="docs/screenshots/head-to-head.png" width="19%" alt="Head-to-head between two players" />
  <img src="docs/screenshots/statistics-image.png" width="19%" alt="Shareable statistics image of a player" />
  <img src="docs/screenshots/help.png" width="19%" alt="Built-in help" />
</p>

Want to try it without playing a whole game first? Import the [demo data](demo/README.md): 12 players and 40 finished
games, to explore the history, the statistics and the charts.

## Feedback

A wrong score, a crash, a broken screen?
[Open an issue](https://github.com/Gamso/skullking_score/issues/new?template=bug.md). For a score, give the rule and
the expected calculation. A JSON export of the game (**History → Export**) helps a lot.

## Contributing

Translations, fixes and ideas are welcome. The architecture, the build, the checks to run and the release process are
described in [CONTRIBUTING.md](CONTRIBUTING.md).

## License and disclaimer

[MIT](LICENSE).

Skull King Score is an unofficial, fan-made app, not affiliated with or endorsed by Grandpa Beck's Games, publisher of
Skull King. You need the card game to play.
