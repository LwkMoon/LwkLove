<div align="center">

<img src="docs/home.png" width="250" alt="Home: a golden arc joins two lights over a city at dusk"> <img src="docs/kiss.png" width="250" alt="Two thumbs meet and gold hearts beat around them"> <img src="docs/draw.png" width="250" alt="A heart drawn with light on a shared page">

# LwkLove

**One sky, two of you.** A private little world for couples who live far apart.

</div>

## Get it

1. On your Android phone, download [`LwkLove.apk`](https://github.com/LwkMoon/LwkLove/releases/latest/download/LwkLove.apk) and open it.
2. Android asks whether your browser may install apps, because this isn't from the Play Store yet. Allow it, then tap Install.
3. Tap **Invite my person** and send them the link. They install LwkLove too and open the link on their phone.

Android 8 or newer. No account, no ads. Want to see it alone first? Tap **Look around first**.

## What you two can do

| | |
|---|---|
| **Thumb kiss** | Hold your thumbs in the same spot, and both phones share a heartbeat |
| **Heartbeats** | Tap the sky, and a spark flies along the arc to them |
| **One sky** | Your two cities, both clocks, the real moon, the distance and the days until you meet. The lights move closer as the day comes |
| **Live drawing** | You see each other's lines while they're drawn, and the last one stays on your home screen as a widget |
| **Today's question** | You read each other's answer once you've both replied |
| **Games** | Four Moons, and This or That |
| **Watch together** | YouTube in sync. Play, pause and skip work for both |
| **Moods and goodnights** | Say goodnight, and the windows on your side of the city go dark |

## Private

What you share is encrypted on your phone and opens only on your partner's. The server passes it along and can't read it.
Everything waits there only until it's delivered. The [privacy policy](store/privacy.md) says it in full.

## Good to know

- While LwkLove is open, everything arrives right away. While it's closed, news can take 15 minutes or more to show up.
- Android only for now. There's no iPhone version.
- To delete everything on both phones and the server: Settings, then Unpair.

## Build and test

- `app/` the Android app, in Kotlin with Jetpack Compose
- `server/` a small Cloudflare server, one room per couple
- `store/` the store text, the privacy policy and the script that paints the sky

```powershell
cd server; npm install; npm run dev
```

With a phone plugged in and USB debugging on:

```powershell
adb reverse tcp:8787 tcp:8787
.\gradlew installDebug
```

`adb reverse` lets the phone reach the server on this PC. To run the tests, keep `npm run dev` running:

```powershell
cd server; npm test
.\gradlew testDebugUnitTest
```

The app tests also draw every screen into `~/.lwk-build/LwkLove/shots`. `node server/test/partner.mjs new` starts a pretend partner, so you can try everything with one phone.

`local.properties` can hold `love.server` (the server's address) and `love.fcm.project`, `love.fcm.app`, `love.fcm.key`, `love.fcm.sender` (Firebase, for instant notifications).
`keystore.properties` signs release builds: `file`, `alias`, `storePassword`, `keyPassword`. Never share or commit either one.

## License

[MIT](LICENSE). Newsreader and Figtree are under the SIL Open Font License, see `licenses/`. City data comes from `city-timezones` (MIT).
