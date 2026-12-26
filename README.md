<img src="docs/images/icon.svg" width="112" align="right" alt="DadPlayer icon: a face made of headphones, a play button and a moustache">

# DadPlayer

[![Checks](https://github.com/albertocsouto/dad-player/actions/workflows/checks.yml/badge.svg)](https://github.com/albertocsouto/dad-player/actions/workflows/checks.yml)
[![Coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Falbertocsouto.github.io%2Fdad-player%2Fcoverage%2Fcoverage.json)](https://albertocsouto.github.io/dad-player/coverage/)
[![Release](https://img.shields.io/github/v/release/albertocsouto/dad-player)](https://github.com/albertocsouto/dad-player/releases/latest)
[![License](https://img.shields.io/github/license/albertocsouto/dad-player)](LICENSE)

**One phone, two players at once.** Songs or stories for the kids on the phone's speaker, your music or your podcast on your Bluetooth headphones. Moms, grandparents and babysitters are welcome too.

Android normally sends everything to the same output. DadPlayer is a music and podcast app with two independent players: one always plays on the speaker, and the other always on your headphones. Each has its own queue, volume and media controls. [Try how they behave](https://albertocsouto.github.io/dad-player/) without installing anything.

<p align="center">
  <img src="docs/images/library.webp" width="24%" alt="Album library with both players at the bottom, one on the speaker and one on the headphones">
  <img src="docs/images/player.webp" width="24%" alt="Full-screen player with the cover, the progress wave and the volume">
  <img src="docs/images/podcasts.webp" width="24%" alt="Podcasts, with the episodes in progress on top">
  <img src="docs/images/dark.webp" width="24%" alt="An album page in the Darcula theme">
</p>

## Features

**Two players**
- Each player sticks to its output. If the headphones disconnect, theirs pauses and never jumps to the speaker.
- The headphone buttons always control the headphones, whatever the speaker is playing.
- A call pauses both. When it ends, the headphones go on, and the speaker waits for you: it never starts by itself.
- Other apps play on the headphones while the speaker goes on.
- Separate volumes, a volume limit for the speaker and a sleep timer for each player.

**Music**
- Plays the files on your phone: MP3, AAC, FLAC, Ogg Vorbis, Opus and WAV.
- Browse by album, artist, genre, song or folder, with search, playlists and M3U import and export.
- Mark folders as kids' music to keep it in its own tab.

**Podcasts**
- Follow any RSS feed, or search the Apple Podcasts directory, with charts by category for 178 countries.
- Import podcast lists in OPML, the standard format.
- Downloads, playback speed and progress shared by both players.
- Your own audio files and folders work as podcasts too, and YouTube channels show up as lists that open in the app you choose.

**Backup**
- Save your podcasts, what you've played and your settings in a file, and import it on another phone.

**Interface**
- Material 3 with dynamic color, plus light and dark themes from popular code editors.
- English and Spanish. Supports large text, landscape and screen readers.

<p align="center">
  <img src="docs/images/podcast.webp" width="24%" alt="A podcast with its episodes, some of them played or in progress">
  <img src="docs/images/volume.webp" width="24%" alt="The volume of both players, with a limit for the speaker">
  <img src="docs/images/search.webp" width="24%" alt="Search results for songs, albums and artists">
  <img src="docs/images/card.webp" width="24%" alt="Android's media controls, with a card for each player">
</p>

## Privacy

There are no accounts, ads or analytics, and everything stays on your phone.

- The app can only read the folders and files you choose. It doesn't ask for access to your music library.
- It only connects to the servers of the podcasts you follow, to YouTube if you follow a channel, and to Apple's directory when you search for podcasts.
- The country of the directory comes from your phone's language settings, not from your location, and you can choose another.
- The playback log, which helps find out why the music stopped, is only shared if you do it yourself.

## Install

You need Android 12 or later, and Bluetooth headphones for the second player.

Download the APK from the [latest release](https://github.com/albertocsouto/dad-player/releases/latest) and open it on your phone. Android will ask you to allow installing apps from your browser. The app doesn't update itself: install newer versions over it, and your data stays.

To build it from source, you need JDK 17 and the Android SDK:

```sh
./gradlew installRelease
```

Your build is signed with your own debug key, so Android won't install it over a downloaded one. Export a backup in Settings before switching between them.

It's developed on a Pixel 9a and on the Android 17 emulator. Other phones may route audio differently: if something doesn't sound where it should, please open an issue with the playback log (Settings › Playback log).

## How it works

Playing two things on two outputs sounds simple, but Android isn't designed for it. Some of the problems this app solves:

- **Two players on one output.** Android mixes audio in threads, and each thread plays on one device. The players use different audio modes to land on different threads.
- **Audio focus.** If each player requested it, they would pause each other. The app has a single request, and the speaker's player steps out of it while headphones are connected.
- **Background playback.** Each player has its own foreground service. With a single one, Android ends up muting the player that goes on.
- **One volume.** Android only lets apps change the volume of the output in use, so the speaker's is computed in decibels on its own scale.

[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains these and other findings in detail.

It's written in Kotlin with Jetpack Compose, Media3 ExoPlayer, Room and Coil.

## Contributing

Issues and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains how to build, test and format the code, including how to simulate Bluetooth headphones on the emulator.

## Credits

The music and podcasts in the screenshots are fictional. Their covers use [Open Access](https://www.clevelandart.org/open-access) images (CC0) from the Cleveland Museum of Art.

DadPlayer isn't affiliated with Apple or YouTube.

## License

[MIT](LICENSE)
