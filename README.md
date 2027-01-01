# Two apps, one project
- **Xoolo🔥** (`app.xoolo.arcade`) talks to Sariya's site (xoolo-arcade). Content: `app/src/xoolo/`.
- **Appkena** (`app.xoolo.appkena`) talks to Deeqo's site (yaxye-deeqo). Content: `app/src/appkena/` (her questions exported exactly as written).
- Same features and design; only name, icon, website and content differ. GitHub builds both; the Termux script downloads both APKs.
- Refresh content: `node --experimental-strip-types scripts/export-content.mjs <site-source> <xoolo|appkena>`.

# Our Little World: Android app (2.0: Stage 1 + Stage 2)

A native Android app for Sariya's site (Vercel project `xoolo-arcade`). It is built with Kotlin, Jetpack Compose, MVVM-style state and Material 3, styled like the site.

It talks to the **same Vercel backend, the same room and the same Redis data**. It never creates a room and never resets anything.

## New in this update (2.36.0)

- Chat: swipe a message right to reply.
- Double-tap a message to react with a heart (again to take it off).
- Hold a message for many more emoji reactions.
- Sounds for kisses, "love you", "daddy" and "mommy".
- "Xoolo" in a message: golden glow, sparkles, her name and a shimmer sound.

## New in this update (2.35.0)

- The whole app is dark again, same layout, with light text.
- Incoming call: swipe to answer.

## What's in Stage 1
- **Sign-in with your existing seat.** On the website, go to Settings → Android app → *Get a sign-in code*, then type the 8-character code once in the app. The code works one time only, for 10 minutes.
- **PIN lock.** If the app lock is on, the app asks for the same PIN as the website. The PIN is checked on the server only.
- **Home** (quiet look), from top to bottom:
  - the date and greeting;
  - today's two photos, with "Add yours" and the streak (swipe to see earlier days);
  - both clocks, today's moods and the distance;
  - the moon line;
  - today's question (answer it, see both answers, past answers);
  - the index: Pictures, Our Week, Our World;
  - Recently.
- **Pictures:**
  - filters (all, favourites, by you, by my love), grouped by month;
  - add up to 20 photos at once, with progress;
  - full-screen viewer with swipe, pinch zoom, heart and favourite;
  - delete your own photos.
- **Our Week:**
  - week navigation and a day-by-day chart;
  - day details and the week in words;
  - the week played as a story.
- **Chat** (neon look):
  - live messages with honest presence: typing, recording, "Viewing the chat", "Reading older messages", last seen;
  - Delivered and Seen, where Seen only counts when you are at the newest message;
  - reply, reactions, copy, edit, unsend;
  - photos, voice messages (record and play), videos, stickers and call entries;
  - view-once messages that open a single time;
  - older history loads as you scroll up;
  - a failed message stays on screen with Retry.
- **Music** (neon look):
  - one shared player for both of you: play, pause, previous, next, seek, shuffle, repeat;
  - the queue, favourites, recently played, YouTube search or pasted links, and adding a song from the phone;
  - **uploaded songs play in the background** with the notification and lock-screen player;
  - YouTube plays on the Music screen only, because of YouTube's rules. The video is never covered.
- **Settings:**
  - private notifications and message previews;
  - lock now, change PIN, recent security activity, sign out other phones;
  - haptics, signing this phone out, and versions.
- **Notifications:**
  - while the app is open or was used in the last 2 minutes, from the live connection;
  - when the app is closed, through Firebase. This needs the optional setup below.

## New in 2.0 (Stage 2)
- **Home redesign:** one clean thing. Today's two photos, big, with nothing written on or under them; swipe for earlier days, with a soft glow from the photos behind. Today's question, clocks, moods and the moon moved to **Our World** (top-right button). The bottom bar keeps the same look and now has the website's five tabs: Home, Games, Chat, Music, Watch.
- **Pictures:** no date text on the thumbnails any more.
- **Games** (same rules as the website, live on both phones, invitations included):
  - Tonight's two games, all eight kinds: Me or You?, Truth or Dare, How Well Do You Know Me?, If We Were Together, 5 Seconds (typed), Have You Ever, Riddles (with the timer) and Your Voice (record, listen, react).
  - The Question Lounge: Deep Dive, Mind Match, Read My Mind, Hot Seat.
  - Would You Rather 🌶️.
  - Questions I'd Love to Ask, with the questions exactly as written.
- **Watch Together:** shared YouTube (search or paste a link), your uploaded movies (resume where you stopped) and direct video links, all kept in sync.
  - Also: the lobby ("waiting for your love"), play, pause, seek, next, stop, the queue, favourites, reactions, and a little chat under the video.
  - Vimeo, Dailymotion and other websites open on their own site, because they can't be synced.
  - Invitations from the website pop up in the app.
- **Calls:** voice and video, phone to phone (WebRTC, same as the website). Calling the website from the app and the app from the website both work.
  - Ringing, answer, decline, mute, camera off, flip camera and speaker.
- Uploading new movies still happens on the website.

Netflix Together isn't confirmed.

## Privacy and keys
- No API keys, signing keys or secrets are in this project.
  - Photos, voice notes and songs load only through the private room key, plus the PIN cookie when the lock is on.
  - Nothing is bundled into the app and nothing gets a public link.
- The sign-in token and PIN cookie stay in the app's private storage, which is excluded from backups (`data_extraction_rules.xml`).
- `google-services.json` and keystores are in `.gitignore`. Firebase config reaches the build only through a GitHub *secret*.

## Build the APK from your phone (GitHub Actions)
You only need Termux and a GitHub account.

1. Unzip this project, for example:
   ```
   cd ~ && rm -rf xoolo-android && unzip -o ~/storage/downloads/xoolo-android-stage1.zip && cd xoolo-android
   ```
2. Run:
   ```
   bash build-on-github.sh
   ```
   - The first time, it shows a code and a link. Open the link in Chrome, sign in to GitHub and type the code.
   - It then creates your **private** repo `xoolo-android` and uploads the project.
   - GitHub builds the APK (about 5–10 minutes).
   - The APK downloads to **Downloads/OurLittleWorld-apk/OurLittleWorld-debug.apk**.
3. Or download it by hand: github.com → your repo → **Actions** → the latest "Build Android app" → **Artifacts** → `OurLittleWorld-debug-apk`. This is a zip with the APK inside.

### Install on your Samsung
1. Open **My Files → Downloads → OurLittleWorld-apk** and tap **OurLittleWorld-debug.apk**.
2. If Android blocks it, tap **Settings** and turn on **Allow from this source** (for My Files), then go back and tap **Install**.
3. Open **Our Little World** and type the sign-in code from the website.

The debug app is called "Our Little World" and installs next to the website; it doesn't replace anything. Later updates install over it and keep you signed in.

## Optional settings
- **A different website address:** if your site isn't `https://xoolo-arcade.vercel.app`, add it in GitHub → repo → Settings → Secrets and variables → Actions → **Variables** → `XOOLO_BASE_URL`, then run the build again.
- **Notifications while the app is closed (Firebase):**
  1. On console.firebase.google.com, create a project and add an Android app with package **`app.xoolo.arcade.debug`**. Add `app.xoolo.arcade` too, for the future release build.
  2. Download `google-services.json`. Open it, copy all the text, and paste it in GitHub → repo → Settings → Secrets → Actions → **New repository secret**, named `GOOGLE_SERVICES_JSON`.
  3. In Firebase → Project settings → Service accounts → **Generate new private key** you get a JSON file. Put its text in Vercel as the env var **`FCM_SERVICE_ACCOUNT`** (Production) and redeploy the website.
     - Google retired the old "server key", so this JSON replaces it.
     - Never paste it in a chat or commit it.
  4. Build again and install the new APK over the old one.

## Developer notes
- `app/src/main/java/app/xoolo/arcade/core/` is plain Kotlin (no Android).
  - It is a port of the website's `net.ts` Conn: long-poll sync, presence with `away`, chat events, uploads, the link code and the PIN.
  - `coretest/run.sh` compiles it and runs it against the website's local test server. Start that first with `node --experimental-strip-types test/localserver.ts` in the website source.
- `scripts/export-content.mjs <website-source>` copies the daily questions and sticker names into `assets/content.json`, in the original order.
- The server side of the sign-in code and Firebase push is in website **14.4.0**: `link/claim`, `rooms/:id/linkcode`, `fcm.ts`, and the `push` op with `fcm`.
