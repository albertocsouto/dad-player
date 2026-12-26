# Architecture

A single-module app without dependency injection. `App` creates one instance of each component and keeps it for as long as the process lives.

| Package | Contents |
| --- | --- |
| `library` | The music: granted folders, tag reader, covers, database, playlists, search and sorting |
| `podcasts` | Subscriptions, feeds, downloads, progress, podcast lists and the podcast directory |
| `backup` | The file with the podcasts and the settings |
| `playback` | The two players, their outputs, volumes, media sessions and services |
| `ui` | The screens |
| `ui/design` | The design system the screens are built with |

The logic that doesn't depend on Android (audio rules, volume scales, tags, feeds, sorting) is in separate classes. Everything but the views has tests, which run on a simulated phone when they need Android. See [TESTING.md](TESTING.md#unit-tests).

### Where the state lives

There is a single view model, `AppViewModel`, instead of one per screen. This is deliberate:

- Most of the state doesn't belong to a screen. Music keeps playing without any, so the players, the library and the podcasts belong to `App`, and they already expose their state to the UI. A view model per screen would only forward calls to them.
- `AppViewModel` holds what does belong to the UI: the navigation stack, the searches and the forms. The pages and the searches are also saved for when Android closes the app in the background.
- Screens get the components from `App` (`LocalContext.current.app`), or as parameters. They only contain layout and what's needed to show it. Other logic goes in plain classes that receive their dependencies, so they can be tested without Android: `AddressForm`, `PodcastFollower`, `PodcastFinder`, `ReorderState`.

If a screen gets its own state and logic that must survive a rotation, put it in a class like those and keep it in `AppViewModel`.

## Playback

`Decks` owns the two players (`Deck`) and what they share. A `Deck` wraps an ExoPlayer and refuses to play when it shouldn't, whoever asks: the UI, a notification or the headphones.

### Outputs

- Each ExoPlayer sets its output with `setPreferredAudioDevice()`. It's only a preference, so `DeckOutput` checks the real route and mutes the player if Android sends it elsewhere.
- Android mixes the audio of each output thread for a single device. Two players on the same thread both sound on the device of the first one, so they use different audio modes (`OutputMode`).
- When the headphones disconnect, their player is muted before it pauses, so not even one sample reaches the speaker. When they reconnect, it doesn't resume by itself.
- When all active sounds have a preferred device, Android sends any new sound there too. With only the speaker's player active, another app would start on the speaker even with headphones connected. `OtherAppsRouter` silences the player for an instant, which makes Android decide again.

### Audio focus

- `AudioFocus` holds the only request of the app, and `FocusPolicy` decides what it means for the players. With one request per player, they would pause each other.
- With headphones connected, other apps play there. The speaker's player leaves the focus, so it doesn't pause them and they don't pause it. It then learns about calls from the audio mode.
- The speaker's player never resumes by itself, not even after a call: a sound that everybody hears only starts when the user asks.
- After a call, Android returns the focus about a second before the headphones' audio. Their player waits for the call to end.
- Android returns the focus whenever the app that took it "for a moment" releases it, even the next day. After five minutes without a call, `AudioFocus` leaves the line, so nothing starts by itself. It also does if the user presses play meanwhile.

### Background

- Android 17 mutes background audio unless the app has a foreground service that was started while visible.
- Each player has its own service and notification: `PlaybackService` for the headphones and `SpeakerForegroundService` for the speaker. A single service would have to switch notifications when only the other player goes on, which leaves dead media cards behind. If it doesn't switch, Android removes it from the foreground ten minutes after its player pauses, and mutes the other one.
- Ten minutes after a pause, a service leaves the foreground, and Android closes it soon after. A headphone button starts it again through `MediaButtonReceiver`, and Android's media card by connecting to it as a media browser.

### Media controls

- The sessions are platform `MediaSession`s, updated directly from the player. Media3's sessions go through controllers, whose updates arrived late or not at all when the card restarted the service.
- Only the headphones' session is active. Headphones send "play" or "pause" depending on what the phone reports, and Bluetooth follows one player per app.
- Android names the phone's current output in every local media card. To show the speaker in its card, the app publishes it as a media route (`SpeakerRoute`) and binds the session to it.

### Volume

- Android has a volume per output, but apps can only read and change that of the output in use: the headphones', unless only the speaker's player is playing.
- With headphones connected, the speaker's player gets quieter with ExoPlayer's gain, calculated from Android's decibel table (`Scale`).
- To get louder than the phone's speaker volume, `Volumes` silences the headphones for half a second, waits until Android switches the volume to the speaker, and raises it. Raising it before would make the headphones louder.
- The gain never goes above 1, because Android clips the signal and it distorts.
- The volume table is read once, outside calls. During a call Android returns other values.

## Library

- There is no media permission. The user grants folders with Android's folder picker, and the app walks them through the Storage Access Framework. Android doesn't notify changes, so it scans them at start and when it comes back after five minutes.
- A track's id is derived from its document id, so it's the same whichever granted folder contains it. Playlists and queues survive when folders are added and removed.
- `TagReader` reads the tags directly from the files, because Android's `MediaMetadataRetriever` misses some of them, such as WAV tags and the Vorbis date. Android fills in what it doesn't find. Increase `TAGS_VERSION` when it improves, so that every file is read again.
- An album is identified by its album artist and its name. Without an album artist, by its folder and its name. Folders such as "CD1" and "CD2" count as their parent.

## Podcasts

- Episodes are `Track`s with negative ids, so they share the queues with songs. Playlists only accept songs.
- Progress is stored apart from the episodes, so refreshing a feed can't overwrite it. Both players share it, and only report it after moving (`EpisodeTracker`).
- The user's own audio is a podcast too: one per folder, plus one for individual files. The files stay where they are.
- Android keeps up to 512 folder and file grants per app, and drops the oldest ones, which are the music folders. The app stops adding individual files before that.
- Android's download service gives up at the fifth redirect, so the app follows the redirects first.
- YouTube channels use their official feeds, which have the last 15 videos. Videos open in another app: playing only their audio would be against YouTube's terms.
- The country of the directory is the region of the phone's languages. The SIM card, the network and the IP address would also give one, but they say where the user is or who their operator is. The user can choose another, such as someone abroad or with the phone in another language (`PodcastCountry`).
- Apple has podcasts for 178 countries, and answers with an error or an empty chart for the rest. Without a known region, the app uses the United States.
- Nothing runs in the background. Feeds are refreshed when the Podcasts tab opens, at most once an hour.

## Backup

- A backup is a JSON file with the podcasts, their episodes, the progress and the settings. It leaves out what another phone can't open: the downloads, the granted folders and the user's own audio.
- The progress of the user's own audio is included. Ids come from the path of each file, so the progress returns when the user adds the same folder again.
- Importing adds to what's there. For each episode, the most recent progress wins.
- The names in the file are those of the classes (`Backup`, `Podcast`, `Episode`, `Mark`). `BackupsTest` reads a file from the first version, so it fails if a change would break older backups.
- The playlists aren't included, because they have their own format (M3U).

## Interface

- Screens can only use the components, sizes, colors and animations in `ui/design`. `DesignSystemTest` fails otherwise. If something is missing, add it there.
- Each touch causes a single movement, and nothing bounces (`Motion`). Content that loads later must not move what's already on screen.
- The keyboard covers the page instead of resizing it. Use `WindowInsets.edges` instead of `safeDrawing`, which includes the keyboard.
- Theme colors are adjusted until they are readable on every surface they are used on (`ReadableColors.kt`). `ThemeContrastTest` checks every theme.
- Texts are in resources: English in `values` and Spanish in `values-es`. The playback log is always in English, so it can be shared in issues.

## Storage

- `library.db` holds the music library, the playlists and the state of both players. `podcasts.db` holds the subscriptions, episodes, progress and downloads.
- Schemas are exported to `app/schemas`. Any change to an entity needs a migration.
- Each player's queue and position are saved a second after a change, every 15 seconds while playing, and when the app goes to the background. They are restored at start without playing.
