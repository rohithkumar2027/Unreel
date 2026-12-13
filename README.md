<h1 align="center">Unreel</h1>
<h3 align="center">Anti Brain Rot App</h3>

<p align="center"><img src="art/app_logo.png" alt="Unreel" height="256"></p>
<p align="center">
  <a href="https://opensource.org/license/gpl-3"><img src="https://img.shields.io/badge/License-GPL_3.0-blue.svg?color=3F51B5&style=for-the-badge&label=License&logoColor=000000&labelColor=ececec" alt="License: GPLv3"></a>
</p>

**Unreel** is an open-source Android application designed to help users avoid excessive consumption of brain rot by blocking distracting content like Instagram Reels, TikTok, and YouTube Shorts. 

Using Android's accessibility permissions, the app detects and blocks this type of content whenever it appears on the screen.
Since the app requires accessibility permissions, which can have sketchy uses, Unreel is fully open-source.


## Features

- **Hide Reels & Shorts tabs** *(new)*
  Removes the Reels button from Instagram's bottom bar and the Shorts button from YouTube's, so the short-form feed
  looks like it doesn't exist in the app. Turn it off in **Settings → Hide Reels & Shorts tabs** to show them again.
  On Android 11+ the cover uses the bar's real colour, read from the screen next to the button (only those pixels,
  in memory; nothing is saved), so it blends in whatever theme the app uses.

- **Reel counter at the top** *(new)*
  While you watch Reels or Shorts, a small pill sits at the top-centre of the video showing how many reels you've
  watched in this app session and how much of your daily or interval allowance you've used. Taps and swipes pass
  through it. The count starts when you open the app and keeps going while it sits in the background; it only resets
  when you close the app from the Recents screen. Each app (Instagram, YouTube, TikTok, …) has its own count.

- **Reels from friends, nothing more** *(new)*
  During locked time you can still open a reel a friend sent you in an Instagram DM, but only that reel. Swipes
  over it are blocked (taps on like, share, mute, etc. still work), and if you reach another reel anyway you are
  sent back to the chat. Controlled by **Settings → Videos sent in DMs** (on by default).

- **Block All**  
  Instantly block access to all supported platforms, including Instagram Reels, TikTok, YouTube Shorts, and Facebook Reels.

- **Daily Limit**  
  Set a daily limit for how long you can spend on supported platforms. Once the limit is reached, access is blocked for the rest of the day.

- **Harder Pause** *(new)*
  Pause blocking for a few minutes, but not on impulse: you first wait on a "Take a breath" screen (15 s by default)
  and you get a limited number of pauses per day (3 by default). Both are adjustable in **Settings → Harder Pause**.

- **Reel history** *(new)*
  A home-screen card shows how many reels you watched today (per app) and over the last 7 days. It can be turned off
  or cleared in **Settings → Reel history**; the data stays on your phone.

- **Interval Timer**  
  Set intervals for usage and breaks, allowing controlled social media access throughout the day.

- **Usage Tracking**   
  Keep track of how much time you’ve spent on Instagram Reels, TikTok, YouTube Shorts, and Facebook Reels.

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01-less-scrolling.png" alt="Less scrolling, more living" width="200">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02-choose-your-cap.png" alt="Choose your daily limit" width="200">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03-set-your-rhythm.png" alt="Set an interval timer" width="200">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04-keep-the-chats.png" alt="Keep videos sent in DMs" width="200">
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05-timeline-averages.png" alt="Daily timeline and weekday averages" width="200">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06-usage-history.png" alt="Usage history" width="200">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/07-built-on-trust.png" alt="Open source, no ads, no tracking" width="200">
</p>

## Troubleshooting

**Unreel stops working or Android says the service is "not working"**

Some phones stop apps running in the background when you clear them from recent apps. This takes the accessibility service down with them. Unreel shows a warning when this happens. To fix it:

1. Open Accessibility settings, then turn Unreel off and on again.
2. Tap **Allow background activity** in Unreel and confirm the system popup. On some phones you also need to allow background activity in the phone's own settings:
   - **Xiaomi / Redmi / POCO (MIUI, HyperOS):** turn on **Autostart** and set Battery saver to **No restrictions**.
   - **Huawei / Honor:** in App launch, set Unreel to **Manage manually** with Auto-launch and Run in background turned on.
   - **Oppo / Realme / OnePlus:** turn on **Allow auto launch** and **Allow background activity**.
   - **Vivo / iQOO:** turn on **Auto-start** and **Allow high background power consumption**.
   - **Samsung:** set battery usage to **Unrestricted** and remove Unreel from **Sleeping apps**.

More device-specific tips are at [dontkillmyapp.com](https://dontkillmyapp.com).

# Architecture

Unreel app architecture is inspired by the Google open source project [Jetcaster](https://github.com/android/compose-samples/tree/main/Jetcaster), published under the [Apache License](https://github.com/android/compose-samples/blob/main/LICENSE).

Some icons used in this app are obtained from [Icons8](https://icons8.com).

## Credits

Unreel is a modified fork of [Scrolless](https://github.com/duartebarbosadev/scrolless) by Duarte Barbosa,
licensed under the [GNU GPL v3](LICENSE). Changes from the original:

- Renamed the app to Unreel (package `com.unreel.app`).
- Added the option to hide the Reels / Shorts navigation tabs.
- Replaced the draggable timer with a reel counter pinned to the top of the video.
- During locked time, a reel sent in an Instagram DM can be watched on its own, without scrolling to other reels.
- Harder Pause (countdown and daily limit), reel history, and the real bar colour for the hidden tabs.
