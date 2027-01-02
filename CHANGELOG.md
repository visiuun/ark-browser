# Changelog

What's new in every version of Ark, newest first. Ark shows this same list in **Settings › Updates › Version history**.

## 1.23.0 (2027-01-02)

- **Downloads go on when you leave Ark**: Android cut the connection a few seconds after Ark left the screen, so a longer download stopped. It now keeps running in the background until it's done.
- **Pause, Resume and Cancel in the notification** of a download, and tapping it opens your downloads. A paused or stopped download says how far it got instead of vanishing from the notifications.
- **On the island**: with [Rebar](https://github.com/visiuun/rebar) installed, downloads show on its island with the same buttons, and say when they're done.

## 1.22.0 (2026-12-28)

Faster pages and smoother glass on slower phones, and developer tools.

- **DevTools**: Menu › Site Settings › DevTools opens developer tools for the page you're on: a console that runs JavaScript, the page's elements and their styles (tap something on the page to find it, edit it or delete it), everything the page loads, its cookies and storage, and its scripts and style sheets. They only run while they're open, so pages aren't any slower for having them.
- **Match Ark is quicker**: recolouring a page takes much less work while it loads, most of all on big sites like GitHub. Pages look the same as before.
- **Frosted and gradient glass scroll more smoothly** on phones with a slower graphics chip. They look the same as before.
- **No more black page** after turning Frosted glass off in Settings.
- **Status bar icons are easy to see again** on light pages while Ark is dark: the strip behind them now stays dark, also on phones whose theming app keeps the icons white.

## 1.21.0 (2026-12-26)

- **Version history**: Settings › Updates › Version history lists what changed in every version of Ark, and works offline. The same list is in `CHANGELOG.md` on GitHub.

## 1.20.1 (2026-12-25)

- **Sign-ins no longer get stuck on "Verifying it's you…"**: when a site asked for a passkey or security key and Google refused, the page kept waiting for minutes. Now it hears back right away, so the site can move on, and Ark tells you why.
- **Settings are honest about Google's passkeys**: Google only opens its passkeys and security keys for browsers on its own approved list, and Ark isn't on it yet. Ark can't change that by itself. Until then, choose another way to sign in ("Try another way" on Google's page), or on Android 14 and newer keep your passkeys in an app that lets you trust Ark, like Bitwarden.

## 1.20.0 (2026-12-24)

- **Pinned sites in your own order**: hold a pinned site, then drag it where you want it. Works on the home page and in Search, and the home screen widget follows the same order.
- **Download with**: pick an installed download manager in Settings › Your stuff, and downloads go there. The app gets the file's address but not your sign-ins, so when you come back Ark offers to download the file itself. Private tabs always download in Ark.
- **Opening a downloaded file** now asks with Android's own question, which has "Always", so you can set a default app for each kind of file.
- **No more flicker with the keyboard**: a page used to be laid out again on every frame while the keyboard moved. It now changes size once, and stays completely still behind the search sheet.
- **Back on the blank home page**: a Back swipe from the edge could count as a tap on the page and open Search. It now leaves Ark the first time.
- **Ark Spin**: flick anywhere on the page, not just on the logo. Flicks in the same direction add up, one the other way brakes, touching the logo no longer stops it dead, and it rolls on to upright without turning back.

## 1.19.1 (2026-12-24)

Two fixes for people who run their own servers, and for anyone using frosted glass.

- **Visit anyway**: when a site's certificate can't be verified (self-signed or expired, for example), the warning page now lets you open it if you trust it. Ark shows such a site as not secure, and forgets the choice once it is closed. Sites that insist on a valid certificate still can't be bypassed.
- **Pages scroll all the way down**: with frosted glass or "Hide bar while scrolling" on, the last lines of a page could stay stuck behind the bottom bar, most of all in web apps like Pangolin and Sonarr. At the end of a page it now moves up clear of the bar, or the bar slides away.
- **Gradient glass** no longer covers the last line of a page while the bar is hidden.

## 1.19.0 (2026-12-22)

Easier with one thumb, and harder to unpin by accident.

- **Recent tabs at the bottom**: the tab switcher's list can start from the bottom, with the tab you used last nearest your thumb and older ones above it. Turn it on from the view button in the tab switcher, or in Settings › Menu & gestures. Off by default.
- **Safer unpinning**: holding a pinned site, on the home page or in Search, now shows a small × on each pin instead of removing it. Only tapping the × unpins.
- **Ad blocker in Site Settings**: tap its row to open uBlock Origin's panel, where the power button turns it off or on for that site.
- **Slimmer search widget** for the home screen.
- **Smoother Private toggle**: its colour spreads across the search bar, and the tab switcher fades between Tabs and Private.
- **Less storage**: Ark no longer keeps the installers of its built-in add-ons after setting them up (about 6 MB for uBlock Origin). Leftover ones are deleted.

## 1.18.2 (2026-12-21)

- **Gradient glass with "Hide bar while scrolling"**: the glass used to stay behind as a dark band at the bottom after the bar slid away. It now leaves with the bar.
- **New installs start in the Chunky font**, with rounded edges and the Vibrant palette. If you already have Ark, your font stays as it is, whether you picked it or not.

## 1.18.1 (2026-12-21)

Fixes for frosted glass.

- **Scrolling with Frosted glass on** was very slow: the page was being handed to the engine again on every frame it drew. It is now only handed over when it is created or resized.
- **Ark's home page** now runs underneath the bottom bar while Frosted glass is on, so the bar blurs it smoothly instead of the page stopping at the bar. With search and pins kept at the bottom (Settings › Home), the home page still ends above the bar.

## 1.18.0 (2026-12-21)

Frosted glass, as an experiment.

- **Frosted glass** (Settings › Appearance › Effects, Android 12 and newer, off by default): the bottom bar, the menu, search and long-press sheets and the find bar blur what is behind them, web pages included. It is experimental: pages can scroll less smoothly while it is on, and protected or HDR video may not play.
- **Gradient glass**: the bar has no edge. The page goes from sharp above the bar to fully frosted at the bottom.
- **Glass strength**: a slider for how much the glass blurs and how much of the page shows through.
- **OLED black** is now off for new installs, and **Vibrant** is the palette style they start with. If you changed either setting, yours is kept; if you never touched them, Ark switches to the new ones with this update.

## 1.17.1 (2026-12-21)

A new look for the pink app icon.

- **Blossom** is redrawn: a bubblegum pink background, Ark's white cards and two small hearts, in place of the cloud shapes. If Blossom is already your icon, it changes with this update.

## 1.17.0 (2026-12-21)

Pick Ark's app icon, and clear recently closed tabs.

- **App icon**: nine icons in Settings → Customise appearance, each shown as it will look. **Theme** follows the colour you chose for Ark (your wallpaper, Ark pink, a preset or your own colour). **Original** is Ark's pink icon whatever your colours are. The others are Light, Dark, Pride, Blossom, Sunset, Aurora and Gold.
- The home screen shows the new icon after you leave Ark. Site shortcuts on your home screen keep working and take the new icon's badge. Some home screens move a changed icon back to the app list, so you may need to place it again.
- **Recently closed tabs**: History now has **Clear** for the whole list and a delete button on each tab. **Clear history** forgets them too.

## 1.16.3 (2026-12-20)

Less battery use.

- **Background tabs**: silent videos (autoplaying clips and adverts) kept running after you switched to another tab or left Ark. They now pause and carry on when you come back. Anything with sound keeps playing as before.
- **Match Ark on every website**: it kept re-checking the whole page while it loaded and changed. It now looks only at what changed. In our tests this cut the processor time of Reddit pages by about a third and GitHub pages by about 15%; simpler sites were already light and stay about the same. Sites should look as they did.

## 1.16.2 (2026-12-20)

- **Buttons that fit**: with a wide font, large text or a long translation, "Search instead" under a Browse for me answer was squeezed into a tall column of broken words. Buttons now move to the next line instead. The same fix covers the buttons in Summarize, Translate, Site Settings and the account sign-in prompt.

## 1.16.1 (2026-12-20)

- **Free AI works again**: Summarize and Browse for me failed with "AI service error (HTTP 400): Invalid model or alias" because Pollinations, the free service Ark used, switched its free text service off. Ark now uses free models through [Kilo](https://kilo.ai) instead. Still no account and no key, and nothing to set up.
- **What that means for your data**: as before, a page's text is only sent when you ask for a summary or an answer, and never from private tabs. The free service may log what it's sent and use it to improve its AI. Ark now says so next to the option and under each answer. If you don't want that, pick your own provider in Settings › AI, or keep summaries on-device.
- **Clearer errors** when an AI service is busy or turns a request down.

If you use your own AI key, nothing changes.

## 1.16.0 (2026-12-18)

- **Customize site**: give any website its own look, from Menu → More → Customize. Keep its colours, make it match Ark, or tint it with a colour you pick. Change its font, letters and zoom, swap light and dark, hide parts of the page, show only one thing, or add your own CSS.
- **Match Ark everywhere**: one setting makes every website follow Ark's colours and theme. A look you set for a single site overrides it.
- **Customized sites**: a list in settings of every site you have changed.
- **Looks you can share**: copy a site's look, paste it on another site, or let Ark surprise you.
- **Launch animation in your colours**: the opening animation now follows Ark's theme and colours instead of the default ones.
- **Readable status bar**: status bar icons follow the theme on full-page screens.

The restyle code is based on work by [meowarex](https://git.cafe/meowarex), credited in the app's About page.

## 1.15.1 (2026-12-18)

- **Text that fits**: with a wide font (Chunky), a large interface or text size, or a long language, labels no longer wrap onto several lines or get cut off. This fixes "Private · 0" breaking across three lines in the tab switcher, and the same problem in the settings choices, pinned site names, the Bookmarks / Reading list switch and field hints.
- **Spaces line up**: your spaces now sit level with "All" and "+" in the tab switcher.
- **Logo in your colours**: the Ark logo on the blank home page follows your colour and palette style.
- **Dialogs and menus follow your sizes**: interface size and interface text size now apply to dialogs, full-page pickers and pop-up menus too, and so does the haptics setting.
- **Long words break properly**: a word too long for its line breaks at a syllable with a hyphen, by the rules of the language Ark is showing.
- **Smaller fixes**: preset colours no longer touch at large sizes, the AI provider list has room around its text and one Save button instead of two, and the selected "All" chip and snackbars are easier to read with custom colours.

## 1.15.0 (2026-12-18)

- **Customise appearance**: Settings has a new Appearance screen where you can make Ark look the way you like.
  - **Colour**: use Ark's pink, your wallpaper's colours, or your own colour, from 12 presets or a picker with hue, saturation, brightness and hex and a live preview. Palette style sets how colourful it is: Balanced, Vibrant or Expressive.
  - **Text**: keep your phone's font or switch to Google Sans Flex as it is, Chunky or Tall, with sharp or rounded edges. Lexend and OpenDyslexic are there as reading fonts.
  - **Layout**: home page cards can be Filled, Outlined or Plain, next to the corner and size sliders.
  - **Effects**: turn bouncy animations and haptic feedback on or off.
  - The theme, website theme and text size settings moved to the same screen. Your current theme and colour carry over.

## 1.14.1 (2026-12-15)

- **Faster updates**: Ark now downloads updates over several connections at once and replaces slow ones. GitHub limits each connection, which could make an update crawl along at 1% every few seconds.

## 1.14.0 (2026-12-15)

### New
- **Bookmarks and reading list**: Menu › More › **Add to…**. Bookmarks have folders, show up while you type in Search, and import from or export to the bookmarks file other browsers use.
- **Tabs your way**: a compact list view and grouping by site. Hold a tab to pin, bookmark, duplicate or move it.
- **Your menu, your gestures**: Settings › Menu & gestures lets you move or remove menu items and choose what each swipe and long-press on the bottom bar does.
- **Within thumb reach**: the tab switcher's controls, and the home screen's search and pins, can sit at the bottom. The bar is slimmer in landscape.
- **Lock tab**: hand someone your phone with only one page usable until you unlock Ark.
- **Exit & clear**: closes your tabs, erases history, cookies and site data, and quits. Bookmarks stay.
- **Block cookie banners**: turn on uBlock Origin's cookie notice list from Settings.
- **Fewer distractions on YouTube**: Site Settings can hide Shorts, recommendations, comments or thumbnails.
- **No AI if you don't want it**: one switch removes Summarize and Browse for me completely.
- **Pin any address** from the home screen with **Add**.

### Fixed
- **Clear** closes only the tabs you're looking at. It used to close tabs in your other spaces too. Pinned tabs stay open.
- Audio keeps playing when you switch to another tab.

## 1.13.1 (2026-12-15)

- **Tab grid scrolls**: with lots of tabs open you can now scroll the grid to reach older ones. In the grid, swipe a tab sideways (or tap its ✕) to close it.
- **Faster card view**: a quick fling now skims through many tabs instead of stopping at the next one.

## 1.13.0 (2026-12-14)

### Independent interface text size
Keep Ark compact and give menu labels more room to read. In **Settings → Appearance**, you can now set **Interface size** to **75%** and **Interface text size** to **100%**, or choose your own combination.

Both sliders go from 75% to 125% in 5% steps and have separate Reset buttons. The new slider starts at your previous interface size so the update preserves your current look. Website text size stays separate.

Thanks to @ScoobyVI for suggesting this and explaining how you use the 75% layout!

## 1.12.2 (2026-12-14)

- Ark can check for updates through the GitHub releases page if your network can't resolve `api.github.com` or the API is unavailable.
- After a failed check, Ark tries again the next time you launch it at least 15 minutes later. You can always tap **Check now** in Settings.
- OLED black is now the default in dark mode. Ark keeps your saved preference.

## 1.12.1 (2026-12-14)

### Fixed
- **uBlock Origin backups**. Choosing a backup in Android’s file picker now brings up the restore confirmation. This also fixes file selections that silently failed on websites.
- **Ark Spin**. The logo follows your finger more closely, ignores swipes through the center, and settles upright. Pausing before you lift your finger stops the spin. A quick tap still opens Search.

Thanks to @ozaku-png for reporting the backup problem and @jmm1112 for sharing his spinner and layout ideas!

## 1.12.0 (2026-12-14)

### New
- **Follow-up chat in Summarize.** Summarize is now a full page. With AI answers on, ask a follow-up question under the summary; long-press one of your messages to edit it and send it again.
- **Full pages instead of pop-ups** for Search engine, Secure DNS, Encrypted backup and Profiles. *Clear browsing data* now lives in History.
- **Search engine page** shows each engine's own icon and lets you add a **custom search engine** (an address with `%s` where the search goes).
- **Ark Spin**: a second logo for the blank page. It spins on its own momentum like a fidget spinner and grows while you hold it. Pick it under Home › Logo (Ark Fling is still the default).
- **Settings remember where you were** when you come back from AI provider, passwords and other sub-screens.
- **Animated splash** on Android 12 and newer: the two cards swing into place at launch.

## 1.11.1 (2026-12-14)

### Fixed
- **Tab switcher on tablets**. It opens as a grid on wide screens, the card view is now a normal-sized card instead of the whole screen, and the grid/cards choice is remembered instead of resetting every time you open it.

### New
- **Settings show only what applies.** The Ark home options (clock, weather, Wikipedia…) appear only when Ark home is the homepage, *Filters & allowed sites* only when the ad blocker is on, and the AI provider and Browse for me only when AI answers are on.
- **Auto-open keyboard** switch in Home. Off, Ark starts without opening Search; tap + when you want it.
- **Blank page:** only the logo opens Search now, not a tap anywhere.
- **App lock:** choose to lock right away or after 1, 5, 15 or 30 minutes, and turning the lock off now asks you to confirm first.
- **Screenshot restriction** in Privacy & security: no screenshots or screen recording, and a blank screen when sharing.
- **Show in menu** switch for each add-on.

## 1.11.0 (2026-12-13)

### New
- **17 languages.** Ark now speaks Czech, German, Greek, French, Italian, Japanese, Korean, Dutch, Polish, Portuguese (Brazil), Russian, Swedish, Turkish, Ukrainian and Simplified Chinese, besides English and Spanish. It follows your phone's language, or pick one in **Settings › Language**.
- **Your own menu tiles**. Hold any tile at the top of the menu to swap it for another tool, such as Translate, Desktop site, Reader, History or Downloads. The same dialog has a switch for two rows of four tiles, and Reset brings back the default four.

## 1.10.0 (2026-12-13)

- **Ark in Spanish.** The whole app is now available in Español: menus, settings, the password manager, prompts, the tab switcher, error pages, reading mode and notifications.
  - Ark follows your phone's language. To choose yourself, go to **Settings › Appearance › Language** (System, English, Español); it switches on the spot.
  - Widgets and Ark's entries in other apps' menus follow the phone's language.
- **Ready for more languages.** Each language is one file that maps Ark's English texts to its own, and anything a language doesn't have yet is shown in English. The README explains how to add one.

Thanks to @DarskoDev for asking.

## 1.9.3 (2026-12-13)

- **Add-on panels.** Every add-on's toolbar button now sits at the bottom of the menu (Menu › **More**). Tap **uBlock Origin** to open its panel: switch it off for the site you're on, pick an element to block for good, zap one just for now, or open the dashboard. The number beside the name is what it blocked on the page.
  - Any other add-on with a toolbar button gets one too, and opens its own panel the same way.
  - **Add-ons** › tap an add-on › **Open** does the same, next to **Settings**.
- **Add-ons can open, switch to and close tabs**, so buttons such as uBlock Origin's "Open the dashboard" now work.
- The Add-ons screen shows each add-on's own icon.

Thanks to @ozaku-png for asking.

## 1.9.2 (2026-12-12)

### Fixed
- **Profile pictures update straight away.** After choosing another picture for a profile, or switching it back to a letter or a symbol, the old picture stayed on screen until Ark was reopened. The editor, the profile list and Settings now show the change immediately.
- **Choosing a picture with a lock on.** With the app lock or a locked profile, opening the photo picker could lock Ark and close the profile editor before the picture was set. Ark now stays open while you pick.

## 1.9.1 (2026-12-12)

- **Lock a profile.** In Settings › Profiles, edit a profile and turn on **Lock this profile**. Opening it then needs your fingerprint, face or screen lock.
  - It locks again when you leave Ark or switch to another profile.
  - The lock screen says which profile is locked and lets you open a different one instead, so you can hand someone your phone with Personal open and keep Work shut.
  - While a locked profile is in use, Ark's preview in Recents is blank (Android 13+).
  - Removing the lock, deleting a locked profile, or saving a backup that includes one asks for the same check.
- **Letter, symbol or picture for every profile.** A profile's picture can be the first letter of its name, any emoji or symbol from your keyboard, or a photo from your gallery. Pick one when you add or edit a profile.

Thanks to @zplus11 for suggesting the profile lock.

## 1.9.0 (2026-12-11)

- **Download speed and time left.** Downloads in progress show how fast they're going and about how long is left (for example "12 MB of 29 MB · 1.5 MB/s · 3 min left"), in Ark and in the notification.
- **Profile pictures.** Give a profile a picture from your gallery in Settings › Profiles. Ark keeps its own small copy, so deleting the original photo doesn't remove it.
- **New AI provider screen.** Settings › AI provider is now a full screen:
  - **Check** sends one tiny request to make sure your key, server and model work, and tells you what's wrong if they don't.
  - **Find models** lists the models your account can use, so you can pick one instead of typing it.
  - Show or hide your API key while typing it.
- **Add-on names in every language.** Add-ons from addons.mozilla.org showed "null" instead of their names and descriptions when the phone wasn't set to English. They now fall back to English when there's no translation.

Thanks to @jmm1112 for suggesting these.

## 1.8.4 (2026-12-10)

### Fixed
- **Browse for me no longer fails with "AI service error (HTTP 413): Prompt too long".** With five pages read, Ark sent the free AI service more text than it accepts (16,000 characters in all). It now splits what fits between the pages it read. Page summaries got the same treatment, since long pages could hit the same limit. If you use your own AI provider, nothing changes for you.

## 1.8.3 (2026-12-10)

### Browse for me, fixed
- **The Browse for me button shows up again.** It used to disappear whenever Ark finished what you typed into a site you've visited before (typing "weather" and getting weather.com, for example). It now stays for anything that isn't an address.
- **Browse for me finds results again.** DuckDuckGo often turned Ark's background search away with a bot check, so Browse for me ended in "Nothing came up". Ark now searches through its own browser engine, and when DuckDuckGo is busy it uses Startpage instead, loaded in a hidden tab the same way you'd open it.
- **Smoother on 60 Hz screens.** The bottom bar no longer redraws every time a page starts or finishes loading; only the loading strip does. On 60 Hz screens and low-memory phones the loading strip is a plain bar instead of the wavy one, which redrew on every frame for as long as a page loaded.

## 1.8.2 (2026-12-09)

### Ark for 32-bit phones
- **New: a 32-bit build, `Ark-armeabi-v7a.apk`.** Many budget phones, especially Android Go phones with 2–4 GB of RAM like the Infinix Smart 9, run a 32-bit version of Android even though their processor is 64-bit. Android said Ark "isn't compatible" on those phones. If that happened to you, install Ark-armeabi-v7a.apk. It updates itself like the normal build.

## 1.8.1 (2026-12-08)

### Interface size, and a crash fix for Android 8, 9 and 10
- **Interface size.** Settings › Appearance › **Interface size** makes Ark's own bars, menus, settings and tabs smaller or bigger (75–125%), without touching your other apps or Android's display size. Websites keep their own zoom. The slider below it is now called **Website text size**, which is what it always changed.
- **Fixed: Ark crashing on Android 8, 9 and 10.** Saving a visited page to history used a database feature those Android versions don't have, so Ark closed shortly after you started browsing. History now saves the same way on every version.

## 1.8.0 (2026-12-06)

### AI answers, spaces, profiles, installable web apps, add-on search, encrypted backup
- **Browse for me.** Type a question in search and tap *Browse for me* (or **Browse** beside a suggestion). Ark reads the top results and writes one short answer with numbered sources you can tap.
- **Your AI, your choice.** Summarize and Browse for me use free Pollinations by default. Or pick OpenAI, Google Gemini, Claude, OpenRouter or any OpenAI-compatible server in Settings › AI and paste your key; it stays on your phone, encrypted. AI only runs when you tap it, never in private tabs.
- **Spaces.** Up to five named, coloured groups of tabs, each with its own pins. Pick one at the top of the tab switcher; tap a tab's badge to move it.
- **Profiles.** Up to five, from the top of Settings, each with its own tabs, history, cookies and sign-ins. Everything you have now becomes **Personal**.
- **Install web apps.** On a site that can be installed, the menu shows **Install**: the app gets its own icon, window, splash screen and back history, and appears in the share sheet if it accepts shared text.
- **Add-ons.** Search addons.mozilla.org right in Ark. Before an add-on is added you see what it will be able to do, in plain words, and choose whether it runs in private tabs. Tap an installed add-on to update it or change that.
- **Listen.** In reading mode, tap **Listen** to hear the article read aloud, with lock-screen and headset controls.
- **Make it yours.** Pick your wallpaper's colours, Ark pink, a preset or any hue, and how round the corners are. **Darken every site** turns sites without a dark mode dark too (Dark Reader, built in).
- **Downloads that survive.** Pause, resume and retry, even after Android closes Ark. A resumed download carries on from where it stopped.
- **Encrypted backup.** Settings › Backup saves settings, profiles, spaces, pins, tabs, history and saved passwords in one file locked with your password, and restores it on another phone.
- **Widgets.** A search bar and your pinned sites on the home screen.
- **Safer, faster.** Updates are only installed if they're signed with Ark's own key. HTTP/3 and TLS early data for sites that support them.

## 1.7.0 (2026-12-01)

### No more blank tabs, sleeping tabs, reading mode, hide anything, filled icons
- **Blank and stuck tabs fixed.** Tabs no longer come back as `about:blank` after a slow or interrupted load, the tabs button and tab swipe can't hang any more, a page that crashed comes straight back, and a link that turns into a download or opens another app no longer leaves an empty tab behind.
- **Sleeping tabs.** A tab you haven't looked at for a while (30 minutes by default) goes to sleep: it keeps its place, history, scroll position and form text, uses no memory or battery, and comes back when you open it. Tabs playing audio or video, on a call, private tabs and sites you mark **Keep awake** never sleep. Choose 5 minutes, 30 minutes, 2 hours or Never in Settings › Tabs & speed. When Ark is in the background, the page in front stops drawing and running timers unless it is playing something.
- **Reading mode.** Menu › More › Reader shows the article alone, in Ark's colours, with the text size you like.
- **Hide anything, for good.** Menu › More › Hide, tap a cookie banner, a newsletter box or a rail of "related" links, then Hide. It stays hidden on that site from then on, before the page draws. Site Settings brings it back.
- **Reopen and duplicate.** A closed tab comes back with its back/forward history, from the Undo note, the tab switcher, Menu › More › Reopen, or Recently closed in History. Duplicate opens a second tab on the same page.
- **Find a tab, finish an address.** The tab switcher can search your open tabs, and the address field completes addresses from your own history as you type.
- **Small things.** Hold reload to reload without the cache. Hold the link button to copy the address without tracking tags. Optionally close tabs you haven't used for a day, a week or a month (they go to Recently closed).
- **Filled icons everywhere**, and a pass over the whole interface for Material 3: larger touch targets, proper labels for screen readers, the menu follows your system text size, tidier shapes and spacing.
- **Under the hood.** Each tab is saved to its own small file, only when it changes. Tab previews, site icons and the home screen's cards are kept on disk instead of in memory.

## 1.6.7 (2026-11-24)

### Faster starts, lighter tabs, newer engine
- **Firefox 161 engine.** Ark now runs on GeckoView 161, the same engine as the latest Firefox.
- **Links open faster.** Opening a link from another app while Ark isn't running is about 0.8 seconds quicker. Settings, your open tabs and the password vault now load in the background while the engine starts, and Ark's own code is compiled ahead of time instead of warming up while you use it.
- **Pages start loading sooner.** Ark opens the connection to a site before you get there: to your search engine when the search sheet opens, to an address as you finish typing it, and to another site the moment your finger touches a link. Never in private tabs.
- **Lots of tabs, less memory.** Tabs you haven't looked at in a while (beyond the five most recent) give their memory back and come back exactly where you left them when you open them. Ark also frees memory when your phone runs low. Tabs playing music or video, recording, or in fullscreen are never unloaded.
- **Smoother tab switcher.** Swiping through tab cards no longer redraws the whole switcher on every frame.
- **Instant home screen.** Weather, Wikipedia and Hacker News stay loaded for a while instead of reloading every time you come back home, and site icons are cached on your phone.
- **Fixes:** a rare crash when several site icons failed to load at once, and history no longer reads from storage on the main thread when you open Settings.

WebGL and 3D run at a steady 60 fps, on par with Firefox.

## 1.6.6 (2026-11-23)

### Bitwarden and other password apps work on password fields again
Since 1.6.3, Bitwarden, Proton Pass and other password apps often didn't offer anything on password fields, only on the email field. They now get asked every time you tap a sign-in field, like in Firefox.

## 1.6.5 (2026-11-23)

### Sign-in fields: the real fix
The "Sign in to..." popup that opened every time you tapped an email or password field came from Ark's own password manager, which showed your saved logins in a dialog that blocked typing. Saved logins now appear in a small bar above the keyboard instead:
- Tap an account to fill it in.
- Or just keep typing. The bar never takes over the field.
- Tap **x** to stop the suggestion on that page.

## 1.6.4 (2026-11-23)

### Sign-in fields, properly fixed
1.6.3 didn't fully stop Android's "Sign in to..." sheet: it kept opening on every tap of an email or password field. Now your password app offers your accounts only the first time you tap a field on a page. Every tap after that brings up the keyboard, so you can type. Don't want the sheet at all? Turn off **Settings > Passwords > Android autofill in pages**.

### Experimental web features on by default
WebGPU, CSS masonry, cross-page view transitions and Web MIDI are now on for new installs. If you turned them off before, find them in **Settings > Advanced > Experimental web features**.

## 1.6.3 (2026-11-23)

### Sign-in fields work again
Tapping an email or password field no longer opens Android's "Sign in to..." sheet every single time. Your password app (Bitwarden, Proton Pass, Google...) offers your accounts the first time you tap a field on a page. After that, tapping just brings up the keyboard so you can type. Don't want the sheet at all? Turn off **Settings > Passwords > Android autofill in pages**.

## 1.6.2 (2026-11-23)

### Passkeys with Bitwarden and other password apps
Fixes "Passkey operation failed because browser signature does not match". Ark is now signed with its new key only. If the error still shows, open **Settings > Passwords > Passkey not working?** and Ark will tell you what to do.

### No more surprise sign-in sheets
Sign-in pages like Google's no longer pop up Android's sign-in sheet on their own. Passkeys still open the system sheet when you choose to sign in with one.

### Use Bitwarden instead of Ark's password manager
Turn off **Use Ark's password manager** in Settings > Passwords, and your autofill app (Bitwarden, 1Password, Proton Pass...) fills sign-in forms instead. Passwords already saved in Ark stay there.

### Videos
- Videos that kept loading forever now play. Protected videos no longer wait on a permission dialog.
- Video pauses for calls and other apps, and picks up again after short interruptions.
- More reliable playback in the background.

### Opening links from other apps
Links opened in Ark from other apps go straight to the page, without Android's "Ark pasted from your clipboard" notice.

## 1.6.0 (2026-11-22)

### Passkeys work
Sign in with passkeys on Google, GitHub, Reddit and everywhere else. Ark now asks Android for them like Chrome does, so they come from Google Password Manager, Bitwarden, 1Password, Proton Pass or Samsung Pass (Android 14+ for providers other than Google). Security keys work too.

### Password manager
Ark offers to save your password when you sign in and fills it in next time. It suggests strong passwords on sign-up forms, and can save payment cards (filled only after your fingerprint or screen lock) and addresses. Everything is encrypted on your phone. Find it in **Settings > Passwords, passkeys & autofill**, with CSV import and export.

### Bitwarden and other password managers
Your phone's autofill service (Bitwarden, Google, 1Password, KeePassDX...) can now fill sign-in forms on web pages.

### Pull to refresh
Pull down at the top of any page to reload it.

### And more
- "Sign in with..." account pickers on sites that use them.
- Media controls on the lock screen and in notifications, and audio keeps playing in the background.
- Print works, from the menu and from sites' own print buttons.
- Settings > Advanced > Experimental web features turns on WebGPU and other features Firefox hasn't shipped on Android yet.

### New signing key
This update moves Ark to a new signing key. It installs over your current Ark as usual.

## 1.5.2 (2026-11-17)

### Fix a mistyped address
When an address doesn't exist, the error page now has an **Edit address** button. It reopens the address bar with what you typed, so you can correct it and load it in the same tab.

### Back works on error pages
If there's nothing to go back to, Back reopens the address bar instead of closing Ark. The bottom bar also comes back whenever a page fails to load.

## 1.5.1 (2026-11-15)

### Faster page loads and searches
On Android, the Firefox engine also asked your network's DNS for each site's "HTTPS record" and waited up to 20 seconds for an answer. Many routers, carriers and Private DNS servers never answer those, so every new site (search results included) could hang, and sometimes failed with "Invalid address · error 37". Ark no longer makes that query.

### Fewer "can't reach" errors
If a site can't be looked up or the connection drops, Ark quietly retries once with a fresh lookup before showing an error.

### Clearer error pages
A site that can't be looked up now says "Can't find this site" instead of "Invalid address", tells you if Secure DNS is on, and **Try again** really retries (fresh DNS lookup and connection, no cached failure).

## 1.5.0 (2026-11-15)

### Forget everything when closed (Settings › Forget & lock)
Like DuckDuckGo: every time Ark starts fresh it erases your tabs, history, cookies, site data, caches and permissions, so it's private browsing all the time. Ark warns you before turning it on and lets you pick sites to keep signed in to.

### Fireproofing
Right after you sign in to a site, Ark asks whether to fireproof it: Fireproof, Not now, or Don't ask again. Fireproofed sites keep their cookies and stay signed in. Manage them in Settings or from a site's info sheet.

### App lock
Open Ark with your fingerprint, face or screen lock. Ark locks when you leave it, and hides its Recents preview on Android 13+.

### Custom DNS
Secure DNS now accepts any DNS-over-HTTPS resolver URL.

### Safer by default
Ark now asks before clearing a site's data or forgetting everything, and closing all tabs can be undone.

### License
From this release Ark is under PolyForm Noncommercial 1.0.0 plus the Ark Additional Terms: free for noncommercial use, credit required. See LICENSE.

## 1.4.2 (2026-11-15)

- Shaking the logo around no longer flips the screen. Ark holds the current screen orientation while the Blank homepage is open, and auto-rotate works again as soon as you open a page.

## 1.4.1 (2026-11-15)

- **Shake it.** Once you've moved the logo on the Blank homepage, it stays loose wherever it lands, like a little thing inside your phone. Shake the phone and it rattles around, slamming into the walls with a thud. Tilting and normal hand movement don't move it.
- **Pin it back.** Double-tap the logo, or drop it near the middle, and it glides back to the centre and stays put. While it's loose, a single tap on it opens search after a short pause.

## 1.4.0 (2026-11-15)

- **Play with the logo.** On the Blank homepage (Settings › Home › Homepage › Blank), grab the Ark logo and it hangs from your finger, turning around the point you're holding. Throw it and it flies, bounces off the screen edges and spins. Scraping along a wall sets it rolling.
- **Haptics.** You feel it when you grab and throw the logo, on every bounce (harder hits give a stronger thud), as light ticks while it spins fast, and when it settles. They follow your phone's touch-feedback setting.
- When the logo comes to rest, it glides back to the centre upright. A tap anywhere still opens search.

## 1.3.7 (2026-11-15)

- **Popups get out of the way faster.** "Closed tab · Undo" now disappears after 3 s, and messages without a button after 2 s.
- Swipe a popup sideways or tap it to dismiss it right away. Undo still works.

## 1.3.6 (2026-11-15)

- Menu tile labels like **Summarize** no longer run into the tile edges when your phone uses a larger text size. They keep some padding and shrink to fit.
- The menu follows the system text size up to 1.15×, so the tiles stay readable without overflowing.
- Menu rows grow when needed instead of clipping their subtitles.

## 1.3.5 (2026-11-14)

- **Tidier menu.** The menu now ends after Site Settings. History, Downloads, Add-ons, Settings, Private, Home, PDF and Print are just below: scroll down, or tap **More**.
- Swiping down on the menu still closes it. If you've scrolled down, the first swipe takes you back to the top.
- **Shorter popups.** Messages like "Downloading…" now disappear after about 2.5 s, and ones with a button (such as "Downloaded … Open") after 4 s, instead of up to 10 s.

## 1.3.4 (2026-11-14)

- The bottom bar's buttons are now vertically centred (the loading bar no longer pushes them down).
- New: **Hide bar while scrolling** (Settings › Appearance). The bottom bar slides away as you scroll down a page and comes back when you scroll up. The page uses the freed space, and fixed footers on websites move with it.

## 1.3.3 (2026-11-14)

- Menu tiles, rows, icons and text are a little bigger than in 1.3.2 (still more compact than 1.3.1)

## 1.3.2 (2026-11-14)

- **Compact menu** — smaller tiles, rows and text below the address bar, so the menu takes about half the screen
- The 8 tool buttons are now one connected grid: round outer corners, tight where the rows meet

## 1.3.1 (2026-11-14)

- Notification icon is now the Ark card with the A cut out (it was a plain square)
- The *Make Ark your default browser* card shows the real app icon
- The address in the menu shrinks to fit long domains instead of cutting them short
- Refreshed README icon and screenshots

## 1.3.0 (2026-11-14)

- **AI summaries that get the point** — Summarize now writes a real summary: a one-line TL;DR, the key points with the names, numbers and dates that matter, and topics. It uses [Pollinations](https://pollinations.ai) (free, open source, no account) and asks before the first use. Private tabs never use it; turn it off in **Settings › Summarize** to keep the on-device key sentences.
- **Smarter page reading** — finds the actual article and skips menus, link lists and footers
- **Homepage** — **Settings › Home › Homepage**: Ark home, **Blank** (just the logo, like Arc) or **any page**
- **User agent** — websites now see `Ark/1.3` after Firefox's user agent (switch in **Settings › Advanced**)
- **Tabs button** — swipe it left or right to flick through tabs; the tab count is centred on the card
- The line above the bottom bar only shows while a page is loading
- App icon: the A is centred on its card
- Fixed garbled characters on the "can't reach this site" page

## 1.2.0 (2026-11-14)

- **Automatic updates** — Ark checks GitHub releases once a day. When a new version is out you get a notification and an **Update available** card on the home screen and in Settings. Tap **Update now** and it downloads the right APK for your phone and installs it with Android's installer. Your tabs, pins and settings stay.
- Turn it off, or check by hand, under **Settings › Updates**
- Settings › About now shows the real version number

## 1.1.0 (2026-11-14)

- **Default browser detection** — Settings now shows when Ark is your default browser (checked every time you come back to the app)
- **12-hour clock** — Settings › Home › Clock: System, 12-hour or 24-hour. Applies to the home clock, hourly forecast and sunset time
- **Sharper icons** — icons are now drawn as vectors: lighter, properly centred, and identical on every phone regardless of system font or bold-text settings
- **Tab switcher** — *Clear* now sits in the bottom bar, like Arc
- **Compact pinned tiles** in the new-tab sheet
- **Theme + OLED** — the theme picker stays usable with OLED black on; OLED applies whenever Ark is dark
- **Weather** — sunrise/sunset no longer cut off; humidity, wind, UV and sun in a 2×2 grid
- Less rounded weather city field
- Ad blocker turns itself back on if uBlock was left disabled after an update

## 1.0.0 (2026-11-14)

First release of Ark — the Arc mobile layout, rebuilt on Firefox's engine so everything actually works.

### Highlights
- Arc-identical layout: bottom bar, slide-up menu sheet, full-screen new-tab search, card tab switcher
- Runs on Mozilla GeckoView (real Firefox engine): location, camera, mic, downloads, file uploads, notifications, PWAs and Firefox add-ons all work
- uBlock Origin built in and on by default
- On-device page summarizer and Firefox on-device translation — nothing uploaded
- Home dashboard from free, key-less APIs: Open-Meteo weather, Wikipedia, Hacker News
- Material 3 Expressive throughout, with a true-black OLED theme
- No ads, no tracking, no account, no Google Play Services

Android 8.0+.
