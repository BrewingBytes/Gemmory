# Gemmory privacy policy

Effective date: 2 December 2026

Gemmory: Diamond Painting ("Gemmory", "the app") is made by BrewingBytes ("we", "us"). This policy explains what data the app handles, why, who receives it and how long it is kept. Contact: andrei.serban@brewingbytes.com.

## The short version

- **Your photos never leave your phone.** We have no servers for your pictures, and the app never uploads them.
- There are no Gemmory accounts. We don't ask for your name, email or phone number, and we never attach a user ID to anything the app sends. If you use Google Play Games, the app tells Play Games which achievements you earned, under your Play Games profile (see "Achievements").
- The app sends Google three kinds of data: **crash reports** (always, to keep the app working), **usage statistics** (only where you allow them) and the **data Google AdMob uses to show ads**. Ads can also come from **Unity Ads**, which receives the same kind of ad data (see "Ads").
- Purchases go through Google Play. We never see your payment details.
- Once a day the app downloads the list of new pictures from **GitHub** (Microsoft). That request carries nothing about you.

## Your photos

When you make a photo canvas, you pick a photo with Android's photo picker. The app crops it, turns it into a gem grid and stores the result in the app's private storage on your phone. All of this happens on the phone.

- Photos, grids and your progress on them are **not** included in Android cloud backups or device-to-device transfers.
- Face detection, which suggests a canvas size when a photo has faces in it, uses Google ML Kit's on-device model. **The photo is not sent anywhere.** ML Kit sends Google diagnostic and usage information about the face detection feature itself, never the image: device model and OS version, app package and version, a per-installation identifier, timing, image size and format, and error codes. Google uses it to measure and improve ML Kit and does not pass it to third parties.
- You can delete a photo canvas from the gallery, delete all of them in Settings → Delete all photo canvases, or uninstall the app. Each of these removes the data from your phone.

## Sharing

When you tap Share, the app makes the time-lapse video (or a before/after picture) on your phone and hands it to the Android share sheet. It goes only where you choose to send it. At a streak milestone you can also share a streak card: your streak number and the bundled or published pictures you finished that week, never your photos or anything made from them. The share text includes a Google Play link to the app. The app counts that a share happened (see "Usage statistics"), never what was shared or to whom.

## New pictures (GitHub)

We publish new built-in pictures without an app update. About once a day, while you're in the gallery, the app downloads a signed list of pictures and any new picture files from GitHub (`raw.githubusercontent.com`), which is run by Microsoft. Nothing is downloaded while you play. A picture scheduled for a later date is downloaded ahead and stays hidden on your phone until that date.

- **What GitHub receives:** what every web request carries: your phone's IP address and a user agent naming the Android version and device model. The app adds no identifier, cookie, account or anything about you or your photos, and sends nothing to GitHub.
- **What it's used for:** only to deliver the files. GitHub's handling of requests is covered by the GitHub General Privacy Statement.
- The pictures are images with no code. The app checks every file's signature and checksum and refuses anything that doesn't match.

## Achievements (Google Play Games)

Gemmory has achievements in Google Play Games, for example "Finish your first picture". If you use Play Games, it signs you in by itself when the app starts (the app shows no sign-in screen), and the app tells Play Games which achievements you earned. You can also sign in from Settings → Achievements.

- **What Play Games receives:** which achievement you unlocked, or how far you are with one (for example 3 of 5 pictures finished), linked to your Play Games profile, and Play Games' own diagnostics. **Never** your photos, the pictures, their names or your progress on a picture. Google gives the app your Play Games player ID, which the app keeps on your phone to remember which achievements Play Games already confirmed.
- **When:** achievements are counted on your phone as you play, and sent while you're in the gallery or Settings. If you're offline or not signed in, they wait on your phone and are sent later.
- **If you don't use Play Games:** nothing is sent, and the app works the same.
- **Who sees them:** you, and whoever your Play Games profile settings allow (friends, everyone or only you). Google Play Games is run by Google under Google's privacy policy. You can delete your Play Games data, for one game or all of it, from your Play Games profile (https://play.google.com/games/profile) or your Google Account.

## Crash reports (Firebase Crashlytics)

The app uses Google's Firebase Crashlytics to find and fix crashes and failures, for everyone who uses the app. We do this on the basis of our **legitimate interest** in keeping the app working and your saved progress safe (GDPR Art. 6(1)(f)). Crash reports are kept to the minimum needed for that:

- **What is sent:** when the app crashes, or when something important fails without a crash (making a canvas from a photo, face detection, making a time-lapse, a purchase step, or reading or saving your progress), a report with the error and the code location where it happened, the app version, the device model, OS version, free memory and disk space, whether the app was in the foreground, and a few technical details about the failure (for example which video encoder failed and how long a time-lapse took to make).
- **If usage statistics are on** (next section), the last few of those app events before a crash are attached to its report.
- **The identifiers:** a random Crashlytics installation ID, created when the app is installed, used only to count how many installs a problem affects, and a random Firebase installation ID that Firebase services use to tell installs apart. Neither is linked to you, your Google account or your advertising ID, and neither is included in backups, so a new phone gets new ones.
- **What is never sent:** photos, pictures or grids, your progress, names, email addresses or any user ID. Before a report leaves the phone, the app removes file paths and photo addresses (`content://` links) from error messages.
- **How long:** Google keeps crash reports for 90 days, then deletes them.

Because crash reports carry nothing that identifies you, there is no in-app switch for them. If you don't want them sent, uninstalling the app stops them, and you can write to us to object.

## Usage statistics (Google Analytics for Firebase)

With your permission, the app uses Google Analytics for Firebase to learn how the app is used, for example whether people finish pictures and whether sharing works, so we can decide what to improve.

- **When it is on:** in the European Economic Area, the UK and Switzerland, only if you agree in the consent form shown when the app first starts (purpose "Store and/or access information on a device"). Until then, and if you say no, the app sends nothing to Google Analytics. Elsewhere it is on by default. You can change your choice at any time in Settings → Privacy choices (where it is shown).
- **The events the app records:** the app's first launch after it's installed (once, after the consent form) and the first gem you place (once, with how many milliseconds after that first launch, whether it was a built-in picture or a photo, and where you opened it from), a picture started or finished (bundled picture or photo, and its size, where you opened it from: the gallery, the Today's picture card, a collection, a weekly event, the evening reminder or the gallery's streak line, for a scheduled picture how many days after its date, the name codes of the newest collection and weekly event it belongs to, and whether it's a mystery picture), a collection completed (its name code), a weekly event's keepsake picture earned (the event's name code, and how many of its pictures you finished that week), the first gem placed on a day (once a day, and where that picture was opened from), a tap on the line about tomorrow's picture, the evening reminder (whether its question was shown and how you answered it, turning it on or off or changing its time, a reminder shown and why: a new picture, today's picture, your streak or a picture you're close to finishing, a reminder that came too late to show and how late, and a reminder tapped), a photo canvas started (and whether you chose fewer, standard or more colors for it), Share tapped and an app picked in the share sheet (and, for a streak card, which milestone), a time-lapse made (its size, whether it worked and how long it took), the first picture finished on a new day (how many days in a row you've finished one), the new day's streak celebration shown (how many days, whether it was a milestone, and whether your day off or a freeze kept it going), the streak screen opened (from where), the gallery's line about keeping your streak shown (once a day) and tapped (what it pointed to: today's picture, a started canvas, a Quick picture or the streak screen), a streak freeze won on the gift wheel (or 5 fills instead when you already hold two) and streak freezes used (how many), a streak repair offered (how many days it would bring back) and made (and whether it was VIP's weekly repair), today's picture started (its size, and whether you're VIP), a fill tool used for the first time on a picture (which tool, the picture's size, and whether you're VIP), an inventory item earned (fills, a photo canvas, an unlock token or a streak freeze, how many, and whether it came from a video, the streak gift, a completed collection or answering where you found the app) or spent, a rewarded video offered, watched or unavailable (and what it was for: a picture, a photo canvas, fills, more colors or a streak repair), a free unlock granted when no video was available, a full-screen ad shown, the VIP screen shown (and from where), a purchase started, cancelled or that Google Play couldn't finish (which product, and from where), VIP or Remove ads bought (and from where), the "Don't want ads?" note after a full-screen ad shown and closed (and how it was closed), an app update offered by Google Play and declined (and whether the update was required), Rate Gemmory, Share Gemmory or How to play opened in Settings, the tips shown again from How to play, and, after your first finished picture, your answer to "Where did you find Gemmory?" if you give one (one of: a video, a group or forum, a friend, searching Play Store, somewhere else, or that you skipped it; it's asked only when this setting is on, and only once). Events carry kinds, sizes and counts only: no picture names, no photo data, no IDs of yours. The one exception is a collection's or weekly event's name code (such as `seaside`): it names a set of pictures we publish, the same for every player, never you or your photos.
- **What Google Analytics adds by itself:** a random app instance ID for this installation (not linked to you, and not included in backups), app opens, sessions and screen views, your device model, OS, app version, language and country, an approximate region derived from your IP address (the IP address itself is not stored), and Google Play purchase events with the product, price and currency. When the app is first opened, Google Analytics also reads the install referrer Google Play keeps for the installation (for example that the install came from a link shared from Gemmory, and which of the app's own pictures was shared, or from the Play Store itself), so installs can be counted by where they came from.
- **Advertising ID:** Google Analytics reads your device's advertising ID only when ad storage is allowed: in the EEA, the UK and Switzerland only if you agreed to it in the consent form; elsewhere by default. We have **not** turned on Google signals and have not linked Analytics to any advertising account, so Analytics data is not used to personalise ads.
- **How long:** user-level data is kept for 2 months. Reports made from it are aggregated counts that don't identify anyone.
- **Sharing:** we have turned off sharing Analytics data with Google for its own products and services. Google processes it for us.

## Ads (Google AdMob and Unity Ads)

Gemmory shows ads through Google AdMob: a short video you choose to watch (to unlock a picture or get another photo canvas) and, occasionally, a full-screen ad after you finish a picture. Ads are never shown while you are placing gems. VIP and Remove ads turn the full-screen ads off.

Each ad comes from Google or from Unity Ads (Unity Technologies), whichever offers more for it in AdMob's auction. To show and measure ads and to prevent ad fraud, Google and Unity may collect:

- your device's advertising ID, app set ID and other device identifiers;
- your IP address, which may be used to estimate your general location;
- how you interact with ads (for example taps and video views) and app launches;
- diagnostic information about the app and the ads software;
- for Unity, an identifier it uses to run its ads software, and whether purchases were made in apps that show its ads (Unity's own disclosure).

Neither of them ever receives your photos, your canvases or anything you make in the app.

In the EEA, the UK and Switzerland, the app asks for your consent through Google's consent form before requesting ads, and Google and Unity show non-personalised or limited ads when you don't consent. In US states with privacy laws, the same form lets you opt out of the sale or sharing of your data and of targeted ads; the app passes that choice to Unity too. You can change your choice at any time in Settings → Privacy choices. You can also reset or delete your advertising ID in your Android settings.

Google uses this data as an independent controller, as described in Google's privacy policy: https://policies.google.com/privacy and in "How Google uses information from sites or apps that use our services": https://policies.google.com/technologies/partner-sites

Unity uses this data as an independent controller too, as described in Unity's privacy policy: https://unity.com/legal/game-player-and-app-user-privacy-policy. Unity lets you ask it to delete the data it holds about you through that page.

## Purchases (Google Play)

VIP (weekly or yearly) and "Remove ads" are sold through Google Play Billing. Google Play handles payment, and we never receive your card or payment details, your name or your email. The app asks Google Play which purchases your account holds, and keeps that answer on your phone so VIP works offline for a while. That record is not included in backups or device transfers. You can manage or cancel VIP in Google Play. Google Play's handling of your purchase is covered by Google's privacy policy.

**App updates.** When the app opens, it asks Google Play on your phone whether a newer version is available, through Google Play's In-App Updates service, and may show Google Play's own update screen. Google Play receives your device's details and the app's version to answer, under Google's privacy policy; the app sends nothing else for it. Which versions must update comes from the signed list of new pictures (see "New pictures"), not from you.

## What stays on your phone

We don't run servers that store your data. What the app keeps (your canvases, progress, settings, the daily photo canvas counter, ad limits and your purchase status) stays on your phone. That includes your daily streak and its calendar (which days counted, how, and which picture you finished first that day). It also includes the evening reminder: if you turn it on, its time and when you last placed a gem or first finished each picture are kept on your phone, and the reminder is made there, from what's on your phone. Nothing is sent to us to decide it, and it never shows your photo.

When the app is opened for the first time after it's installed, it reads the **install referrer** Google Play keeps for the installation (a short text such as "shared from Gemmory, a time-lapse of the built-in picture fox-in-snow"), through Google Play's Install Referrer service, on your phone. A link shared from a built-in or downloaded picture names that picture (never a photo of yours), so the app can open the picture your friend shared: the app sends the referrer nowhere, and once it has opened that picture (or found nothing to open) it deletes the referrer from your phone, at the latest when the app is next opened. It keeps, on your phone, the time of that first launch, whether the first-launch and first-gem events were recorded, and which shared picture it opened and on which day (so it stays free to start that day); none of it is included in backups.

If Android backup is on, Android may include some of it in your own Google backup and restore it on a new phone: your settings (the evening reminder's on/off and time included), your progress on the built-in pictures (including the ones downloaded from GitHub), your inventory (fills, kept photo canvases, unlock tokens and streak freezes), your daily streak and its calendar (which picture's id you finished first each day, never the picture or a photo, and the days you last used a repair), your achievements progress (what you earned and which Play Games player ID it was sent for), and your consent choice. **Never included:** photo canvases and their progress, the daily photo canvas counter, ad limits, your purchase status, the downloaded list of new pictures (it's fetched again), the install referrer and the time of the first launch, whether you were asked where you found the app, and the Crashlytics and Analytics identifiers.

## On iPhone and iPad

Gemmory is being made for iPhone and iPad too. Once that version is available, everything above applies to it, with these differences.

- **Your photos.** You pick a photo with Apple's photo picker, which gives the app only the one photo you choose; the app can't see the rest of your library. The app's temporary copy of it is deleted as soon as it has been read. Your photo canvases, their grids and your progress on them are kept in the app's private storage, **excluded from iCloud and computer backups**, and **encrypted with a key that stays on this device** (it is kept in the iOS Keychain for this device only and is never synced). If a copy of these files ever reaches another device, for example when you move to a new iPhone, it can't be read there, and the app deletes it.
- **Face detection** uses Apple's Vision framework on your device. The photo is not sent anywhere. (ML Kit is used only on Android.)
- **Saving to Photos.** If you choose "Save Video" or "Save Image" in the share sheet, iOS asks whether Gemmory may add to your photo library. That permission lets the app add the file; it can't read your photos.
- **Sharing** goes through the iOS share sheet. The share text links to the app's page, never to anything of yours.
- **Ads and tracking.** At first launch, right after the consent form where it applies, iOS asks whether Gemmory may track you across apps and websites. If you said no to personalized ads in the consent form, iOS doesn't ask, and the ads aren't personalized. If you allow it, AdMob and Unity Ads may use your device's advertising identifier (IDFA) as described in "Ads". If you don't, or tracking is restricted, the app doesn't give them the advertising identifier and the ads aren't personalized. You can change this any time in iOS Settings → Privacy & Security → Tracking.
- **Purchases** go through Apple's App Store, under Apple's privacy policy. We never see your payment details, your Apple Account or your email. If you share VIP or Ads removed with your family through Family Sharing, Apple tells the app that the purchase is family-shared. The app keeps that on your phone and, if you allowed usage statistics, includes "family-shared" with them; it never learns or sends who shared it. Purchases made on Google Play don't carry over to iPhone, and the other way round.
- **Achievements** use Apple's Game Center instead of Google Play Games, in the same way: which achievement you unlocked, or how far you are with one, linked to your Game Center profile, never your photos or pictures. If you don't use Game Center, nothing is sent.
- **Where you found the app.** iOS has no install referrer, so the app reads nothing about how it was installed. Apple may count installs from our tagged App Store links in App Store Connect, in totals only.
- **The streak widget** reads your streak number and its line from a small shared space between the app and the widget on your phone. Your photos are never put there.
- **What iCloud backup may include.** iOS includes an app's data in your own iCloud or computer backup unless the app excludes it. Gemmory excludes photo canvases and their progress, the daily photo canvas counter, ad limits, your purchase status and the downloaded list of new pictures. Everything else the app keeps on your phone may be included: your settings, your progress on the built-in pictures, your inventory, your streak and its calendar, your achievements progress and your consent choice, as on Android, and also the time of the first launch, whether you were asked where you found the app, and the Crashlytics and Analytics identifiers.
- **Your choices.** Delete a canvas, use Settings → Delete all photo canvases, or delete the app. Deleting the app removes its files from your phone. iOS may keep the app's encryption key in the Keychain after that, but with the files gone it has nothing left to open.

## Who receives data

Google, as described above: Firebase Crashlytics and Google Analytics for Firebase process data for us; AdMob and ML Kit as described in their sections; Unity Technologies for ads (see "Ads"); Google Play for purchases; Google Play Games for achievements, only if you use Play Games (on iPhone and iPad, Apple instead: the App Store for purchases and Game Center for achievements, see "On iPhone and iPad"). And GitHub (Microsoft), which receives your IP address and user agent when the app downloads new pictures (see "New pictures"). We don't sell your data, and we don't give it to anyone else. Google, Unity and GitHub may process data outside your country, including in the United States, with the safeguards described in their privacy policies and data processing terms. All of it is sent encrypted (HTTPS/TLS).

## Your choices and rights

- **Consent:** Settings → Privacy choices (in the EEA, the UK and Switzerland) changes your ads and Analytics choice at any time. Withdrawing consent doesn't affect what was collected before.
- **Advertising ID:** reset or delete it in your Android settings.
- **Deleting data on your phone:** delete a canvas, use Settings → Delete all photo canvases, clear the app's storage in Android settings, or uninstall the app.
- **Data held by Google:** because we never attach anything that identifies you, we can't look up, copy or delete the crash reports or statistics of one person. Uninstalling the app or clearing its storage resets the identifiers, so new data can't be linked to old data, and the old data is deleted after the retention periods above (90 days for crash reports, 2 months for user-level statistics).
- Depending on where you live, you may have rights to access, correct or delete personal data, to object to processing based on legitimate interest, and to complain to your data protection authority. Write to us and we will answer within one month.

## Children

Gemmory is meant for adults (18+) and is not directed at children. We don't knowingly collect data from children. If you believe a child is using the app, contact us.

## Changes

If this policy changes, we will update this page and its effective date. The app will be updated to describe any new kind of data use before it starts.

## Contact

BrewingBytes, andrei.serban@brewingbytes.com
