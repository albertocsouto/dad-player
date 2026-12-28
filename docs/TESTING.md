# Testing

## Unit tests

```sh
./gradlew testDebugUnitTest                       # all of them, in about half a minute
./gradlew testDebugUnitTest --tests '*DeckTest'   # one class
./gradlew koverHtmlReportDebug                    # coverage, in app/build/reports/kover
./gradlew koverVerifyDebug                        # fails if the coverage drops
```

Everything but the views is tested. Views are the `@Composable` functions, `ui/design` and `MainActivity`, and the coverage leaves them out, along with the code that Room generates.

The tests that need Android extend `AppTest`, which runs the real app with [Robolectric](https://robolectric.org): its databases, its services and its ExoPlayers. Only what surrounds it is fake, in `app/src/test/java/com/dadplayer/testing`:

- `Phone`: the speaker, the headphones, the calls, the audio focus and the other apps.
- `FakeWeb`: the internet, with only the addresses that a test publishes.
- `FakeStorage`: the files that Android's folder picker offers.
- `RealTimeAudioTrack`: Robolectric's audio track plays everything at once. This one takes as long as the sound lasts.
- `AudioFocusLine`: whether the app is in Android's line for the audio focus. Robolectric doesn't know, and tests read it from `Phone`.

Time only goes by with `advance` and `waitUntil`, so a test can wait ten minutes in an instant. While something plays, use `letItPlay` or `keepPlaying`, because ExoPlayer gives up when the clock jumps and the sound doesn't. Wait for results with `waitUntil` instead of checking them right away: other threads work at their own pace.

These tests check what the app asks Android to do, not what Android does with it. The real output of each sound, Bluetooth and the media cards still need the checks below.

The files for the tag reader tests are in `app/src/test/resources/tags`, and `make.sh` generates them again.

### Do the tests notice the faults?

The coverage says that a line ran, not that a test would notice if it broke. [PIT](https://pitest.org) checks that: it breaks the app in many small ways, such as turning a condition around or removing a call, and runs the tests after each one.

```sh
./gradlew mutationTest -Pmutate='AudioFocus*,FocusPolicy*' -Pwith=DecksTest,RulesTest
```

`-Pmutate` chooses the classes to break, and `-Pwith` the tests to run. Without `-Pwith` it runs all of them, which takes longer. The report is in `app/build/reports/mutations`, and "survived" marks the faults that no test noticed.

Use it on the classes you change, above all in `playback`. The whole app would take too long, so GitHub doesn't run it, and there is no minimum to reach. Some faults can't be noticed: they change nothing, or they're in code that the Kotlin compiler adds.

To catch one that survives, check what the app does rather than what it writes in the log.

## Playback

These commands show where each sound is really playing, and the playback log as it's written:

```sh
adb shell dumpsys media.audio_flinger    # the output device of each track
adb shell dumpsys audio                  # audio focus and devices, and whether Android mutes the app
adb logcat -s 'DadPlayer:*'
```

Things to check after a change:

- Both players at once, each on its output, also with the screen off.
- Disconnecting and reconnecting the headphones while both play.
- A call while both play.
- A call after a queue has ended. Nothing must play afterwards.
- Opening another app that plays sound while only the speaker's player is playing. It must sound on the headphones.
- Resuming more than ten minutes after a pause, with the headphone buttons and from Android's media card.

### Simulated headphones

The emulator has a virtual Bluetooth network since Android 17 (emulator 36.5.11 or later). `tools/headphones.py` joins it as a pair of headphones, using [Bumble](https://github.com/google/bumble):

```sh
pip install bumble grpcio protobuf
adb shell settings get secure bluetooth_address
python tools/headphones.py <that address> keys.json
```

Control them through port 7700, and accept the pairing on the phone the first time:

```sh
echo connect | nc localhost 7700    # also: disconnect, play, pause, next, prev, vol <0-127>, status
```

Simulate a call with `adb emu gsm call 5551234`, and then `accept` or `cancel` instead of `call`.

### Resuming after a long pause

Ten minutes after a pause, Android closes the service. To test it sooner, reduce `LEAVE_FOREGROUND_AFTER_MS` in `PlaybackService`. Then, with the screen off:

```sh
adb shell am make-uid-idle com.dadplayer    # closes the service
adb shell am kill com.dadplayer             # closes the process too
```

Android's media panel may keep broken cards from previous installs, which makes any version fail. If a card doesn't respond, restart the emulator and try again.

## Podcasts

Android 17 blocks connections from apps to local addresses, including `10.0.2.2`. To use a server on your computer from an emulator with root access, map a public address to it:

```sh
adb reverse tcp:8088 tcp:8088
adb root
adb shell sysctl -w net.ipv4.conf.all.route_localnet=1
adb shell iptables -t nat -A OUTPUT -d 203.0.113.10 -p tcp --dport 80 -j DNAT --to-destination 127.0.0.1:8088
```

## Animations

Record the screen with the animations slowed down, and the on-screen keyboard enabled. The emulator hides it by default, along with its effect on the layout.

```sh
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell settings put global animator_duration_scale 5
adb shell screenrecord /sdcard/transition.mp4
```

Placing a thin strip of each frame next to the previous one draws the movement as a curve, where bounces and jumps are easy to see:

```sh
ffmpeg -i transition.mp4 -vf "fps=30,crop=6:ih:270:0,tile=180x1" -frames:v 1 transition.png
```
