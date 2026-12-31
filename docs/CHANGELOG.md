# Changelog

All notable changes to AniSync will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

## [3.6.0] - 2026-12-31

### Added

- **Hold To Edit** - Holding a title's cover now opens your list editor for it, so its status, progress, score or notes can change without opening the title. It works on Discover, in its search and See all lists, on the calendar, in a title's relations and recommendations, on character, staff and studio pages, on profiles, and on the cover at the top of a title's own page. A title on none of your lists opens as Add to list, set to Planning, and the sheet checks your entry with AniList as it opens, so it starts from your latest progress. After you edit a title on its page, its cover on the page you came from points out the hold, once. In the Library a long press still selects. On someone else's profile, holding a list row opens the editor in place of the Add to Planning menu. (#214)
- **Average Score On Covers** - Covers in Discover now show the title's average score in the top right corner, on Trending now, Airing today and the See all pages. A title with no score yet shows none. In the Library it is off by default, because your own score is already on the covers, and Card options in the three dots menu has a Show average score switch. (#211)
- **Formatted Notes** - Notes on list entries now show their formatting, so headings, bold text, links, spoilers and YouTube videos look the way they do in a bio or a post. That goes for the lists on profiles and for your own notes on a title's page. In the Library a tap on the note mark of a cover opens the note right there. (#209)

### Fixed

- **Your Own List Scores** - Scores on your own lists on your profile showed out of 100 whatever scoring system you picked on AniList, because the copy saved on your phone did not say which one they were in. They now follow your scoring system, so an 8 shows as 8.0 / 10, and the lowest score filter on your own lists follows it too. (#212)
- **Full Size Cover** - A title opened from the Feed or from a title's related section kept the small thumbnail of the card in its full screen cover viewer after the page had loaded. It now opens the full size cover. (#213)

## [3.5.0] - 2026-12-08

### Added

- **Lists On Profiles** - A profile's anime and manga lists now open on the profile itself, with search, filters (your list, format, genres to include or leave out, a lowest score), sort and a grid. While you search, the chips count the matches. On someone else's profile each row shows your own entry beside theirs, and a long press adds the title to your Planning list. Links such as anilist.co/user/name/animelist/watching open the matching list and status. (#173)
- **Compare** - Someone else's profile shows how your lists compare on its Overview, and a Compare page lists the titles you share, who rated each one higher, and what only one of you has.
- **Search History** - Discover, Library and Forum search each remember the last ten things you searched for. They are listed while the search field is empty, and as you type, the ones holding what you typed stay listed. A tap runs one again, the cross beside it forgets it, and Clear all forgets the lot. A search is kept when you press the search key or pick a recent one. A switch under General turns it off, which also clears what was kept. (#174)
- **Support AniSync** - Donate is now Support AniSync, in Settings and in About. One button buys a coffee on Ko-fi with GitHub Sponsors beside it, and a thank-you wall lists everyone who has left a tip on either, newest first. Starring, translating, reporting a bug and sharing the app sit below, for anyone who would rather help that way.
- **Motion** - Look and Feel has a Motion choice. Expressive, Material's default, gives movement a little bounce as it settles, and Standard keeps every animation but settles without it. Each choice shows a dot crossing its track the way the app will move, and Android's Remove animations setting still turns them off altogether.
- **Undo And Redo** - The format toolbar in the post, review and reply editors, and in the quick reply sheet, now starts with Undo and Redo, so a format tap on the wrong selection or a pasted link can be taken back. They work with Ctrl+Z and Ctrl+Shift+Z on a keyboard too.
- **Tooltips** - The icon buttons in page top bars, the search bars, the list tools on a profile and a person's banner on a tablet now say what they do in a tooltip, on a long press or when a mouse hovers over them.
- **Keyboard Shortcuts** - With a keyboard, Ctrl+F opens the search on Library, Discover and Forum, Esc closes it, and the down arrow moves from the field to the filters and results below it. Ctrl+F is listed with the system's keyboard shortcuts too.
- **Ukrainian** - Ukrainian joins the in-app language picker.
- **Follow Requests** - AniList's new Follower Requests setting is supported. On a profile that approves its followers the button reads Request to follow, then Requested, and tapping it again offers to cancel. Until they accept, their profile shows a lock and AniList's wording in place of its tabs. A request sent to you arrives in Notifications with Accept and Decline, alerts you behind its own switch, and waits in a Requests tab on your People page while your account takes requests. AniList Settings lists the requests you sent and lets you cancel them.
- **Height** - Character and staff pages show AniList's new height field, in centimetres with feet and inches beside it, as a range when it changes, or as Initial height.
- **Dub Names** - Picking a dub on a title's Characters tab shows the names that dub gives its characters, and every dub group of a language is a choice of its own.
- **Full Staff Roles** - A staff role too long for its card opens in full with a tap.
- **Data Usage** - Settings has a Data usage page. Refresh data chooses how eagerly screens refresh: Automatic refreshes what has gone out of date, Data saver keeps what you see for longer, and Manual refreshes only when you pull down on a screen. Android's own Data Saver makes Automatic act like Data saver. Check for notifications sets how often AniSync asks AniList for new ones, every 15 minutes, 30 minutes, hour or 3 hours, or never. After 3 days without opening the app it checks hourly, after 14 every 3 hours, and after 30 it stops until you open it again. Update widgets in the background keeps the airing schedule and the trending list behind your widgets current, and only while a widget that shows them is on a home screen. User previews in links is off until you turn it on. It looks up the avatar and name of each user a link points to, which costs a request per user, and without it a user's link card shows the name as written in the link. A card counts the requests of the last minute against AniList's limit, with the day's counts and blocks, and Copy usage report puts 14 days of request counts and these settings on the clipboard for a bug report. Nothing is sent anywhere.
- **Updated Line** - The Library and a profile now say when they last loaded, such as Updated 12 minutes ago, once what they show is older than the app would normally keep it, and at any age in Manual.
- **Private Account Posts** - Posting a status from a private account now asks first, since nobody else will see it, as AniList's website does.
- **Grouped Notifications** - The inbox folds notifications about the same thing into one card: the likes, replies and mentions on one post, the comments in one forum thread, the episodes of one show and your new followers. A card names who took part and, when they did different things, counts each, such as 2 replies and 5 likes. Show 5 likes or Show 3 people opens it into a row for each, and Show less folds it again. New and read notifications never share a card, so new activity never pulls old notifications back into New, and read ones only fold together when they came within two days of each other. Opening a card of new followers reads them all, and a card read from the inside keeps its place in New until you leave the inbox or refresh it. Group related notifications, a new switch under Inbox in the Notifications settings, turns it off and lists every notification on its own, as AniList does.
- **Notification Previews** - A notification about a post, a reply, a comment or a message now shows its first picture, GIF, video or YouTube video as a small tile beside its text, counting the rest, and a spoiler as Hidden spoiler. A video shows its first frame and its length. Frames are downloaded once and kept with the app's cache, never on mobile data or another metered connection, where the tile stays plain unless the frame was downloaded before. Clear Cache under Storage removes them with the rest.

### Changed

- **Profile** - Profiles were redesigned around four tabs. The header has a flat banner or a tonal band, the counts with following and followers, Edit profile and the notifications bell on your own profile, and Follow, Message and a menu on someone else's. Tapping your name switches accounts from a menu, which replaces the old account sheet. Overview shows what they are watching, recent updates grouped by day, favourites, the activity grid and the latest review. Reviews, forum threads and comments moved under Activity, where you can post a status on your own profile. About opens as a sheet with the whole bio, previous names and the account details. People lists everyone as rows with Follow and a choice of order, and Favourites loads every favourite of a kind instead of the first 25. On a tablet, or a phone on its side, the details stay in a column of their own beside the tabs, and the list filters sit in a panel beside the rows. (#173)
- **Setup** - The first-run setup was rebuilt. Welcome lets you pick the app's language, signing in says what stays with AniList, and while your account comes over a checklist ticks off the library, the airing schedule, notifications and widgets under your banner and avatar, drawn the way your profile shows them. Three short steps follow: Make it yours picks the accent, theme, display size and bottom bar, How you track sets your title language and scoring on AniList and the screen the app opens on, and Let it run in the background asks for notifications, background refresh, AniList links and the idle app pause. Skip goes straight to the end. The button that finishes the setup no longer falls off a small screen or a large font size. (#200)
- **Pages Open On What You Tapped** - A title opened from Library, Discover, the calendar, search, a profile, or a character, staff or studio page now shows its cover, title, colours, banner, score and your progress from the very first frame, and the card grows straight into it. Only the sections still on their way hold their place, each the size of what fills it, so nothing jumps when they arrive and the page no longer flashes a skeleton before swapping in. Titles opened from an activity, a notification, a review or a link in a post start from their name and cover. Characters and staff opened from a cast list, a search or a link in a post start from their name and picture the same way, a profile opened from someone's name shows their avatar while it loads, a forum thread shows its title, author and categories while its posts load, a review opens on its text, and a post from the feed shows itself while its replies load. On a tablet, a title opened into the side pane shows its cover from the first frame too. A title, character, staff member, studio or profile you already opened comes back complete at once.
- **Page Transitions** - Every page now moves the same way. A new page slides in from the side while the one beneath drifts back a little under a light shade, and going back is the exact reverse, following your finger on a back swipe. Switching tabs slides toward the tab you picked. A card grows into the page it opens and shrinks back into its place, whether it shows a title in Library, Discover, the calendar, search, a See all list, a profile, your notes and favourites, a staff member's credits or another title's page, or a character, staff member, studio, user, review, forum thread or post in the feed. Only the card you tapped takes part, so other cards of the same titles on the page beneath stay where they are. The first title in Trending grows from its banner, and covers fly back to their cards without crossing the top bar or the filter chips above them. Going back while a page is still opening turns it around from where it is. Scrolling right after coming back settles a flying cover into its card at once instead of leaving it trailing behind. The bottom bar slides away and back with the page instead of squeezing it. Every move follows the Motion choice and Remove animations.
- **Faster Starts** - The app now carries a list of the code that starting it and opening its main screens run, so Android compiles that code ahead of time at its next app maintenance and loads what a cold start needs first. On a slower phone a cold start took up to a sixth less time in testing.
- **Search** - Discover and Forum search now wait for the search key instead of searching while you type, which spends far fewer of AniList's requests. Library still filters your list as you type.
- **Support Card** - The tip card only asks after a feature update, at most once every three months and never in the app's first two weeks. Instead of opening over the app at launch it waits for a list edit to reach AniList, and it rises above the navigation bar. Two Not now answers in a row turn it off, as does the new Support reminders switch.
- **Search Style** - Discover, Library and Forum search follow Material's contained style. The search page grows out of the field as it opens and shrinks back into it as it closes, at the pace of the app's other full-screen moves, and the field keeps its rounded shape as it rises to the top. The results fade in on that page without a line under the field, and a back swipe shrinks it toward the far side.
- **Library Search Bar** - On a phone the Library bar now holds two buttons, sort and the menu, as Material's search bar asks, with a search icon in front like Discover's. Grid and List moved into the menu. Tablets keep the toggle in the bar.
- **Smoother Pages** - Collapsing page titles, the status bar fade on a title's page and the press on cards no longer rebuild the page on every frame. Look and Feel draws each section as it scrolls into view, and a profile's banner downloads once instead of twice.
- **Animations** - The top bar snap, toasts, image zoom, charts, the calendar, onboarding, recaps and Updates now move on the app's motion, so they follow the new Motion choice, and the anime and manga toggle's corners now morph as you switch.
- **Recap Time** - The time new recaps notify you is now picked on two scrolling wheels in a smaller dialog, Material's newer picker. The keyboard button beside them still switches to typing it.
- **Posts As AniList Draws Them** - Posts, comments, reviews, bios and character and staff descriptions now arrive as the HTML AniList's website shows, with labelled, inline and nested spoilers built by AniList and the markup cleaned up. Blank lines inside centred text now show.
- **Pasted Links** - A link pasted into a post or reply with letters from another alphabet, such as a title page with native titles on, keeps those letters instead of turning into a run of percent codes.
- **Request Budget** - AniList now counts every query bundled into one request on its own. The app counts the same way, so it paces itself instead of running into the limit, and link previews and a profile's People page and forum posts ask only for what they show.
- **Shared Limit** - When AniList's limit blocks a request and the app saw other devices or apps on your network using it too, the notice now says the limit is shared and that the request retries on its own.
- **Planning Alerts** - The alerts that say a title on your Planning list premieres soon now take one request, asked only when an alert can be due. With Check for notifications set slower than every 15 minutes, a timer runs them when they are due instead of waiting for the next check.
- **Fewer Requests** - AniList allows only so many requests a minute, shared by everything the app does, so screens now ask for less. Library, your settings and the airing times remember when they last loaded, even across app starts, and Discover loads its first three rows and the rest as you scroll to them. Coming back to the Feed, the inbox, the Forum overview, a thread, a profile or a character, staff or studio page shows what the app already holds while it is recent enough, and a pull to refresh within ten seconds of the last one is ignored.
- **Calendar** - The calendar opens on My list when you have anime listed, with Everything one tap away, and keeps a week you looked at for an hour, 6 hours in Data saver and until you pull in Manual.
- **Profile Loading** - A profile no longer reloads itself half a second after it opens unless its data is over ten minutes old (an hour in Data saver, until you pull in Manual), and your own profile reads your list from the phone. The latest review, Status posts and Messages load when you reach them. Follower and following counts are kept for an hour (6 in Data saver, until you pull in Manual), a pull asks for them again, and following or unfollowing someone updates them at once.
- **Search And Pickers** - Discover search shows titles first and fills in characters, staff, users and studios a second later, remembers a search for ten minutes (an hour in Data saver), and scrolling one of those lists asks for that list alone. The title and author pickers wait half a second after you stop typing and remember what they found for as long as a search.
- **Longer Pages** - The Feed, the inbox and See all load their first 50 items in two requests and then 50 at a time, so a long scroll takes fewer requests.
- **Progress Taps** - Tapping + and - on a title's progress sends one save once you pause, and saving a status, a score or a delete on a title's page no longer reloads the page behind it.
- **Link Previews** - A thread page with links to several titles, characters or staff now looks them all up in one request instead of one for each comment, so a card can appear a tenth of a second later.
- **Replies And Edits** - Sending a reply, editing one, or editing a status on its own screen no longer reads the whole activity again each time, and the editor opens on the text the page already holds.
- **Notification Filters** - The inbox filters follow AniList's grouping: All, Airing, Activity, Forum, Follows, Media and Submissions. Choosing Activity opens Messages, Mentions, Replies and Likes in a row below it, and Forum opens Mentions, Replies and Likes. Tapping a chosen one again goes back to the whole section.
- **Image Colour** - Covers, banners and avatars are no longer reduced to fewer colours, so gradients in them no longer band, and they take less memory than before.

### Fixed

- **Profile Redraws** - A profile, your own or anyone else's, redrew itself on every frame while you looked at it, which made its lists stutter on slower phones and cost battery. It now rests when nothing on it moves, and a donator badge or an animated image in a bio stops moving while it is scrolled out of sight.
- **Library Type Switch** - Switching Library between anime and manga showed another list for a moment and kept the counts of the type you left on the list chips. It now lands straight on the list it opens, and the chips wait for their own counts.
- **Language At Start** - With the app set to a language other than the phone's, a cold start on Android 12 and older showed a moment in the phone's language and then started the app a second time. It now opens in the app's language straight away.
- **Double Taps** - Tapping a row twice quickly, such as General in Settings, opened its page twice. A page now ignores taps once it has opened another, in a tablet's side pane as well.
- **Menu Opening** - On slower phones a menu took up to a third of a second to appear and arrived almost fully open, its opening animation spent while its window was being built. Menus now open within the app's own window, about two frames after the tap, and grow from their button. With a keyboard, the menu takes focus as it opens and gives it back to its button when it closes.
- **Tablet Rail** - On a tablet, opening or leaving a page laid out both pages again on every frame while the navigation rail made way. The rail now slides away over the pages, which keep their size.
- **Statistics Eras** - When a list held titles from more years than fit side by side, such as 1995 to 2026, the Eras card under At a glance drew no bars and stacked each year label one digit above the other. Every year from the oldest to the newest now gets a slimmer bar of its own, and the years are named under their bars only when the names fit.
- **Recap Episode Counts** - A recap could count the same episodes more than once, so a 12-episode series showed 33. AniList sometimes keeps an update after merging it into a longer one, or logs one save as two, and the recap added up all of them. Each episode of a title now counts once, and progress logged after a title was completed counts as a rewatch, so it only shows with Count rewatches on. Recaps already on the phone are counted again. (#191)
- **Search From A Title** - Tapping a genre, tag or ranking on a title's page jumped to Discover and left the title behind, so back landed on Discover. The search now opens on a page of its own over the title, and back returns to the title as you left it. (#190)
- **Most Popular Ranking** - The Most Popular All Time ranking on a title's page opened a search showing only your recent searches. It now lists the most popular titles.
- **Profile About** - A short About on a profile lost the first letter of its top and bottom lines to the rounded corners around it.
- **Search Screens** - Discover and Library search now sit on the same surface as Forum search. Picking a category without filters, such as Users, no longer leaves its row of categories pressed against the search field.
- **Supporter List** - The list of supporters was always empty, because it only read current GitHub sponsorships. Tips left on Ko-fi now show up too.
- **Building Recaps** - While Statistics built your first recaps it showed nothing but a spinner, for minutes on a long list, which looked stuck. It now says that the first build reads every list update since January of last year and that AniList's pace limit makes this take a few minutes, with a bar for how far back it has read. A build the phone stops part way carries on from what it had already read the next time, and one that fails waits on a Retry button instead of starting over on its own. (#187)
- **Aired Dates** - On a narrow phone or at a larger display size, a title's Aired dates were cut off after two lines. A start and end date now take a row of their own in Information, and if they still have to wrap, they break between the two dates. A long hashtag such as #VINLAND_SAGA gets a row of its own too instead of breaking in the middle. (#188)
- **Screen Reader** - TalkBack now reads the Library sort button by name, reads an editor's empty field as one item with its hint, and lands on a page's title when moving by headings.
- **Keyboard Focus** - With a keyboard, the focused card or chip shows a ring in its own shape instead of a flat highlight.
- **Title Language** - Titles follow your title language everywhere now. Favourites on a profile showed Romaji whatever it was set to, and related and recommended titles, reviews, activity, link cards in posts, share cards, airing reminders and the home screen widgets kept the language they were loaded in, so a change only reached some of the app. A change now shows everywhere at once. The title language picked while setting up the app is saved to your AniList account, so the next sync no longer switches it back. (#197)
- **Character And Staff Names** - Character and staff pages named people in your title language instead of your AniList name language, and Statistics showed romaji names even with native names on. Names now follow the name language everywhere, and a change to it shows as soon as the app loads them again.
- **Keyboard In Search** - With a keyboard, Tab could move focus onto the page hidden under an open search, leaving nothing on screen to show where it went. Focus now stays on the search.
- **Character Backdrop** - On Android 11 and older, a character page without a backdrop showed the portrait behind the header sharp instead of blurred.
- **Taller Scripts** - In Arabic, Persian and Tamil, wrapped lines could run into each other where the letters stand taller than the app's font. Each line now takes the height its letters need.
- **Switching Accounts** - While the app switched, added or removed an account, a tap on the page under the loading screen still reached it, so it could open a page or save a change for the account being left. The loading screen now takes those taps.
- **Pace Limit On Person Pages** - A character, staff or studio page that ran into AniList's pace limit showed an error page. It now keeps what it shows, waits out the limit and loads by itself.
- **Activity Merge Always** - Choosing Always for Merge consecutive activity in AniList Settings saved two weeks on AniList, while the app went on showing Always. It now saves AniList's own Always. The list offers every time the website does, 3 hours, 2 days, 3 days, 1 week and 2 weeks included, and marks the one your account holds, also when it was set on the website. If you picked Always in the app before, it now reads 2 weeks, so pick Always once more. (#192)
- **Long Pickers** - A picker with more choices than fit on the screen, such as Merge consecutive activity on a phone in landscape, now scrolls below its title and opens on the current choice.
- **Menu Values** - In the Feed menu, the current Merge window was squeezed beside its description and drawn one letter per line. A value next to a long description now keeps its width, and the description wraps before it.
- **Rewatch Finish Date** - Finishing a rewatch with +1 replaced the date the title was first finished with today. It now keeps that date and counts the rewatch, and the editor no longer fills in a missing date for a rewatch, which AniList stopped doing too.
- **Cut Off Labels** - In a row of equal buttons, such as the sort choices in Statistics or the tabs on a profile, a label too long for its share was cut off mid-word on a narrow phone, in a tablet's side pane or at a larger display size, so Chapters read Chapter and the Polish Godziny read Godzin. The labels in a row now share one size and are never cut. When they do not fit, the padding narrows and the icons step aside before the text shrinks, and if one label is far longer than the rest the buttons take widths that follow their labels. A row too narrow even for that ends a label in an ellipsis. (#198)
- **Failed Searches** - A search or a title picker that could not reach AniList could say there were no results, and the calendar could show a week with nothing airing. They now show the error.
- **Many Links** - A post that linked more than 25 titles lost the previews past the 25th.
- **Widgets During A Sync** - The airing widgets could go blank while the app reloaded the airing times, because the old times were cleared before the new ones arrived. They now keep the old ones until the new ones are in.
- **Library Lists** - Creating a custom list in Library sent the All tab to AniList along with your lists. Only your own custom lists are sent now.
- **Message Editor** - Editing a message opened the editor on its formatted text instead of the markdown it was written in.
- **Forum Overview** - The Forum Overview did not follow a thread you replied to, edited or deleted, so it kept the old card until the next refresh. It now updates the card, or drops it when the thread is deleted.
- **Quick Saves** - Tapping + or - while the save of an earlier tap was still on its way could cut that save short, and a return to the old number was then skipped, so AniList and the app disagreed. A save on its way now always finishes first.
- **Cards To Library** - A title added to your list from a card could sit in Library without its title details until the next refresh. Opening its page now fills them in.
- **Followed On A Title** - Retry on a title's discussions did not ask again for the people you follow who rated it when that had failed too. It now asks for both.
- **Next Episode Countdown** - A title kept in the app after its next episode aired could show a countdown stuck at 00:00. The countdown is now left out once the episode has aired.
- **Feed Paging** - When the next page of the Feed could not load, the Feed went on asking for it again and again. It now waits until you scroll.
- **Notification Checks** - With the system's permission for notifications taken away, AniSync went on checking AniList for them in the background. It now stops, and so does a check that started just as you switched notifications off. Opening the app with notifications allowed starts them again. Data usage no longer names the chosen cadence meanwhile, Check for notifications reads Off under the same warning the Notifications page shows.
- **Your Own Profile From A Link** - A link to your own profile, or a tap on your own name, opened it as if it were someone else's, with Follow, Message and a comparison. It opens as your own now, with a way back.
- **Signed Out For No Reason** - A short refusal from AniList could sign out every account on the device at once. The app now asks again for a minute before it treats an account as signed out, and signs nothing out while AniList refuses every account.
- **Recap Year Bars** - The month bars of a yearly recap were too wide for the tile, so November and December did not fit. They are narrower now.
- **Start Screen After A Switch** - Switching accounts reopened the last link the app was opened with instead of the new account's start screen.
- **How They Watch** - Statistics said How you watch on someone else's profile. It says How they watch there now.
- **Rich Text Sheet** - Cancel and Preview in the rich text sheet could break onto two lines.
- **Videos In Posts** - Coming back to a post with a video showed a placeholder for a moment before the video. Its picture is there at once now.
- **Reply And Message Counts** - The alerts for new replies and messages, such as 3 new replies to your status, had a leftover string of the same name beside their counted forms. Weblate mixed the two up and flagged their translations as broken. The leftovers are gone and the counts translate cleanly. (#195)

## [3.4.0] - 2026-11-11

### Added

- **Recaps** - Every month you watch anime in gets a recap on the 1st of the next one, and every year one on 1 January, counted on the phone from your list activity and ranked by the time you spent. Each plays as a story: time watched, your top titles, genres, your biggest day, longest streak and busiest weekday, the month's manga, and for a year the busiest month and the shows you kept up with while they aired. The story plays the opening or ending of your top title from AnimeThemes, every page shares as an image, and the Share Studio offers each page of the story beside the recap's card. A new recap comes with a notification that has Watch and Share card, a banner at the top of Library for a week, and a New mark under Statistics, where a Recaps view on your own profile keeps the past ones.
- **Recaps Settings** - Settings has a Recaps page: monthly and yearly recaps, whether manga and rewatches count, whether recaps name adult titles while adult content is off, the theme song and whether it may use mobile data, how a new recap reaches you and at what time, the defaults for share cards, and the recaps kept on the phone, with a button to clear them.
- **Share Studio** - Sharing a title, character, staff member, review, your stats, your favourites or a recap opens a studio in place of the old sheet. Thirteen templates, each at four sizes from a card for chats to a 9:16 story, swipe under the preview, with colours from the cover, AniList or the app theme, a solid, gradient or blurred artwork background, and switches for what the card shows. On a tablet the preview and the panels sit side by side, and stats and favourites can now be shared there too.
- **Library Tag Filters** - Library search can filter by tag, with the same picker as Search: a search box, categories, and spoiler tags kept shut until opened. A tag only counts above AniList's rank cut-off of 18, as it does in Search, and adult tags stay hidden unless adult content is on. Tags come down in the background on a request of their own, for new titles and once a week, so the library refresh is as quick as before. (#158)
- **Jump Back** - Holding the back arrow lists the pages behind the one you are on, newest first, down to the tab you started from, and a tap on one goes straight there. The tab comes back as you left it. In a tablet's detail pane the list ends on the list the pane was opened from. A tip points it out a few times, and a switch under General turns it off. (#161)
- **Weighted Score Explained** - Tapping the score on a title's page opens a sheet with the weighted and mean scores side by side, a short note on how AniList weights them, and a link to AniList's own explanation.
- **Mutual Followers** - Social on a profile has a Mutual Followers tab beside Following and Followers, listing the people who follow that user back.
- **Remove Followers** - On your own profile, each person under Social, Followers has a remove button on their picture, which asks before removing them from your followers.
- **18+ Options** - With adult content on, the AniList options show the three switches AniList added under it: 18+ titles in search, 18+ titles in quick search, and other people's 18+ activity. Discover search follows the first, the title pickers in threads, recommendations and filters follow the second, and the feed and other people's profiles follow the third. Turning adult content on turns all three back on, as AniList does.
- **Submission Updates** - Notifications say when AniList accepts, partly accepts or rejects a title, staff or character submission you made, with the reviewer's note, and they have a Submissions filter of their own.
- **Open On Profile** - Open on, under General and in the first-run setup, can pin the app to your profile.
- **Media Alerts** - Notifications can ping you for media updates, the new related titles, data changes, merges and removals AniList sends about titles on your lists, and for the outcome of data submissions you sent. Each has its own switch in a new Media section of the notification settings. Only updates that arrive after you install this version are pushed, so the older ones stay in the inbox.
- **Rewatch Count** - A title you rewatched or reread says how many times on its Library cover, beside the notes and priority marks.
- **Donator Badges** - Activities, forum threads and comments, and users in search carry AniList's donator badge beside the name, by the website's rules: Donator for the first three tiers, the donator's own text from the fourth, and the colour cycle from the fifth. A serving moderator's search result shows none, as on the website.
- **Community Guidelines** - About links to AniList's community guidelines.

### Changed

- **Statistics** - Statistics is the second tab on a profile and is split into views on a rail: Overview, Activity, Taste, How you watch, Eras and People, with Recaps on your own profile. Overview leads with your totals and ends in a teaser for each view. Activity has your streaks, busiest weekday and months, Taste the spread of your scores in your own scoring system and how focused or eclectic it is, How you watch the formats and lengths, Eras the decades, and People the staff, voice actors and studios, each list sortable. Genres keep one colour in every theme, picking a tab brings the tabs to the top, and every tab's filters are a rail like Library's.
- **Library Filters** - Filters moved from the sort sheet into library search, behind a chip bar like Discover's, and narrow the search results rather than the lists. Genres can be excluded as well as included, every chosen genre and tag has to match, and filters work with an empty search box. Sort keeps its own sheet, opened from the bar or from a Sort chip in search. (#158)
- **Search Results** - Discover and Library search draw their results with the Library's cards: a row with the cover, two lines of title and either the episode bar or the format, year, length, score and release state, and the Library grid card. In Discover, All previews three of each type with See all in the list and a rail of posters in the grid, and a title ends in its list or in Add to list. Library search groups its rows by list. A rail under the filters picks the category, with the list and grid switch pinned at its start.
- **Search Filters And Sort** - Both searches share one filter bar and one set of sheets: options two to a row, a Clear chip once something is filtered, and a button that shows how many titles are left. Sort is a column and a direction, so every column sorts both ways, and Best match joins while a query is typed. Discover's Type filter became the rail, Airing status has its own chip, and Season moved in with Year.
- **Library Grid** - Cards show the year beside the format and keep both lines of a long title.
- **Studios** - The Studios chip in Discover lists the most favourited studios straight away, and typing a name narrows them.
- **Forum Categories** - Misc left the category rail, since AniList merged it into General, and the new Events category took its place. A thread filed under General stays in General alone, as on AniList, and Site Announcements is no longer offered when writing a thread. A forum last left on Misc opens on General.
- **Weighted Score** - The score AniList used to call average is called weighted, on title pages, in the sort options and in the search filter, which was labelled mean score by mistake.
- **Same Universe** - A related title set in the same universe says so, where it read Other before.
- **Emoji** - Emoji in statuses, messages, replies, forum posts, reviews, bios and notes go to AniList as they are, now that it stores them, and every limit counts an emoji as one character, as AniList does. That makes a lone emoji too short for a reply or a message, as it is on the website.
- **Keeping Up** - Your lists refresh in the background when AniSync comes back after ten minutes or more, and a title's page checks your entry with AniList each time it opens, so episodes and chapters logged on the website or in another app show up without a pull to refresh. (#165)
- **Search Field** - Discover, Library and Forum search move the search field out of the way as the results scroll down and bring it back on the first scroll up, as the bar over Discover does. The filters and the rail stay on screen, and the keyboard closes as the field leaves.
- **Back To Search Results** - Opening a result from Discover, Library or Forum search leaves the search open behind it, so back returns to the results as you left them, scrolled to the same place and with the keyboard closed. On a tablet, Library and Forum search stay in the list pane and open what you pick in the pane beside them. (#175)
- **Pull To Refresh** - A pull only starts when your finger lands with the page already at the top, so scrolling back up never refreshes by accident. The page follows your finger and the loading indicator grows in the space it opens, turning from a circle into a burst as it fills, with a tick once letting go will refresh. Pushing back above that point calls it off. While the refresh runs the page springs back and the indicator stays at the top, cycling through its shapes until the new data is in. (#182)
- **Spoilers** - Spoilers open and close where AniList's website says they do, nested and unmatched markers included. A spoiler in the middle of a sentence stays in the sentence as a stretch you tap, and one written with a label in braces, such as `~!{Episode 12} text!~`, shows the label while it is shut. An open spoiler keeps a faint outline, so you can see where it ends.
- **Spoiler Button** - With several lines selected, the spoiler button puts its markers on lines of their own, which AniList needs to hide them as one block.
- **Profile Donator Badge** - The badge on a profile shows the donator's own text and cycles through AniList's colours the way the website does.
- **Private Profiles** - A profile or activity that is private or was deleted says so, where it showed a general error before.

### Fixed

- **Library Sort** - The direction toggle shows which way the list runs, so Score reads Descending while the highest score comes first.
- **Search Keyboard** - The search key closes the keyboard in Discover, Library and Forum search, so the results it covered come into view.
- **Feed In Spanish** - The feed no longer closes when it groups a run of list updates while AniSync is in Spanish. Anywhere a translation lacks the wording for a count, the English wording shows instead, notifications included. (#160)
- **Share Cards On Android 8** - A shared or saved card no longer comes out as diagonal streaks on phones whose graphics chip pads each row of the image. (#162)
- **Saving Share Cards On Android 8 And 9** - Save asks for storage access the first time and puts the card in Pictures/AniSync as a PNG, as it does on newer versions. Before, it failed every time. (#163)
- **Media Page App Bar** - Opening a title from a Library card no longer leaves the back arrow, favourite and share off the page until the card has finished growing into it.
- **Seasonal Browse** - The Seasonal chip opens the season AniList is in, so December shows Fall instead of the Winter that ended in March. A season picked with a single year also takes in the shows that premiered the December before, as AniList counts them.
- **Review Length** - A review needs 2600 characters without its formatting before it can be published, as AniList now asks, and the counter shows how far there is to go.
- **Thread Body** - A new thread needs a body of at least 10 characters, which AniList requires, instead of failing when it is sent.
- **List Notes** - Notes stop at 6000 characters and rewatches at 1000, the most AniList accepts.
- **Scoring System** - Library scores switch to a new scoring system a few seconds after it is picked, where they kept the old numbers until the list was refreshed. Editing a score in between could save it on the wrong scale.
- **Editing Entries** - The edit sheet, on a title's page or in the Library, opens on your entry as AniList has it. It could open on an older copy, missing progress and dates logged on the website or in another app since, and saving it sent that older progress back to AniList. A title on your list that the library had not loaded yet opened as a blank new entry, and saving that overwrote the real one. The sheet now checks with AniList first even when the page still shows Add to list, and picking a status there, adding to Planning from Discover or to Watching from a notification keeps the progress AniList already has. (#133, #165)
- **Switching Accounts** - A title's page no longer shows the previous account's status and progress on a title the new account has not added. Switching while a list was still syncing could fill the new account's library with the previous account's list, and a change still waiting on the request budget could go out as the new account. Anything that answers after the switch is now set aside, and the sync starts over for the account switched to.
- **Expired Sessions** - When the session of one of several signed-in accounts expires, for example after a password change, AniSync switches to another signed-in account and says which one expired. It used to drop to the sign-in screen as if every account had signed out, with a second notice on top, and an app left there picks the signed-in account again when it opens.
- **Coming Back To The Feed** - Going back to the feed from an activity's replies, a profile or a title keeps your place. It used to swap everything loaded for the first page and drop you near the top. New activity goes on top for the pill to offer, and when more than a page of it came in, the pill reloads the feed instead. (#164)
- **Coming Back To A Profile** - Going back to a profile keeps your place in its activity, social, reviews, stats and list tabs. After a minute on the page, coming back cut the paged lists to their first page and swapped the others for a spinner. Saving an edited status or message, in the feed or on a profile, updates it where it is instead of reloading the list, and a page you come back to below its tabs keeps them pinned at the top. (#164)
- **Muted Notifications** - Notifications muted in the phone's settings stay silent when they stack. Once two or more were showing, the stack took the sound and settings of activity replies, whatever type they were. (#170)
- **Search Rail** - Results in Discover and Library search stop a little short of the rail above them as they scroll, as they do under the rail on Discover, instead of running right up against it.
- **Lists On A Tablet** - Opening the first title beside the Library or Discover list no longer starts the list over, so it keeps its place and anything open on it.
- **Spoilers In Previews** - Notifications, forum comment cards on a profile and Activity History no longer show what is inside a spoiler.
- **Saving Entries** - Saving an entry sends AniList only what you changed in the sheet, so progress, a score or notes changed on the website or in another app while it was open are kept.
- **+1 Progress** - A +1 checks the title with AniList first. When the progress moved on elsewhere, the count takes AniList's number and says so instead of overwriting it, and a +1 AniList turns down goes back to where it started.
- **Add To Watching From A Notification** - Add to Watching on an airing notification adds the title to the account the notification was for, even when another account is active.
- **Activity History** - On the days the clocks change, a day in Activity History lists the same activities AniList counted into its bar.
- **Empty Notifications** - The "No notifications" message sits in the middle of the screen. (#183)
- **Clearing A Biography** - A biography can be emptied and saved, where the editor asked for at least one character. (#177)
- **Joined Date** - The Joined label on a profile is translated with the rest of the app. (#176)
- **Character Pages** - The filter bars on a character's page scroll sideways like the rest of the app, so long tab names are no longer cut off. (#172)
- **Airing Timeline** - The NOW marker fits the whole word in languages where it is longer, and sits on the timeline instead of just below it. (#168)

## [3.3.0] - 2026-10-20

### Added

- **Display Size** - Look and feel offers four sizes, Small, Default, Large and Larger, that scale text, icons and spacing everywhere in AniSync on top of the phone's own display and font size. Sheets, dialogs, menus, tooltips, toasts, the image viewer, the share dialogs and the expanded search all follow it. (#148)
- **App Icon** - Look and feel lets you pick the launcher icon from Ink, White, Blue and Sync. The new icon appears once you leave the app. (#151)
- **Score On Finishing** - Finishing a title with the + on a Library card or with the tracker on its page opens a sheet that asks how it was, with the same scoring and note as the edit sheet. It only asks when the entry has no score yet, never for a title added straight to Completed, and a switch under General turns it off. (#153)
- **Copy Titles And Names** - A long press copies the native and app bar titles on a media page as well as the main one, the titles and synonyms sheets copy any entry, and character, staff and studio headers copy their names. (#152)
- **Theme Credits** - Openings and endings list their performers and the characters they sing as, audio-only versions that play over the cover art, variant names such as English Version or TV Version, and insert songs behind their own filter.
- **Custom Colour** - A custom colour can be entered or pasted as a hex code, with a preview of its primary, container, tertiary and surface roles.
- **CMF Colour Style** - A new colour style that keeps to one hue with deeper tinted surfaces.
- **What's New Badges** - After an update, New and Moved badges point at the settings that were added or moved, with a dot on each screen on the way there, until each one has been opened or two weeks have passed.
- **Polish & Traditional Chinese** - Both join the in-app language picker.

### Changed

- **Settings** - Behaviour settings moved out of Look and feel into a new General screen: start screen, app lock, tab gestures, haptics, language, streaming service and the score prompt. Look and feel took in the Theme page and became a visual screen with previews for theme, display size, colours, bottom bar, avatars and app icon. Cover quality is picked inline in Storage, and languages are listed by their own names with the system default first.
- **Title Colours** - With colours from artwork on, a title's palette carries into its reviews, discussions, openings and endings, relation and recommendation grids, and the review and thread editors. A review takes its title's colours wherever it is opened from, links and Recent Reviews included, and statuses and threads opened from someone's profile keep that profile's colour. (#157)
- **Colour Spec** - Colour schemes built from a seed follow the 2026 Material colour spec. Tonal Spot, Neutral, Vibrant and Expressive change with it, and the other styles look the same.
- **Rich Text Editor** - Format buttons that do not fit move into an overflow menu, the character counter sits inside the text field, and the composer sheet opens fully and fits landscape, where the toolbar moves into the app bar on phones.
- **Predictive Back** - A back swipe on a detail page shrinks it away from the edge the swipe started on.
- **Encrypted Client Hello** - Images, uploads and AnimeThemes resolve through the system DNS, so on Android 17 a host that publishes an Encrypted Client Hello config, AnimeThemes among them, no longer has its name sent in the clear.
- **Performance** - Colour schemes built from a seed are cached across screens and prepared off the main thread, so title, review and profile pages and Look and feel open without a stall.
- **Platform** - AniSync targets Android 17 and moves to Compose Material 3 1.5, Coil 3, Apollo Kotlin 5.2 and Media3 1.11.

### Fixed

- **Add To List** - The menu offers Custom again. It opens the full edit sheet before the entry exists, so a title can start out private instead of showing up in the activity feed first. (#154)
- **Date Picker** - Switching an entry's date back to the calendar no longer flickers. (#156)
- **Media Details** - Returning to a title no longer flashes its loading skeleton, and reviews open from the media pane on tablets and other two-pane layouts.
- **Reviews** - The review text keeps a readable width on wide screens.
- **Links** - AniList studio links and the calendar link open in the app, AniList URLs that point at a deeper tab (a title's characters, a user's anime list) land on the page they belong to, and a link meant for another signed-in account survives the switch with a working back stack.
- **In-App Updates** - The updater downloads the build made for the phone's processor instead of always the 64-bit ARM one, which 32-bit phones could not install. The installed version picks the file, so a 32-bit phone still needs 3.3.0 installed by hand, and every update after that works in the app.
- **Notifications** - A tap opens AniSync directly even when a second build, such as a debug or preview build, is installed, instead of showing an app chooser.
- **Widgets** - A widget whose covers pass the system's bitmap limit draws its rows without covers instead of failing to update.
- **Video Player** - WebM clips that keep their index at the end, like the one in AniList's markdown guide, play again, and the error card stays hidden while the player retries on its own.
- **Library Queue** - On narrow phones and at large display sizes the progress count drops its "out" instead of cutting the state line short.
- **Tabs** - Labels on equal-width tabs shrink to fit instead of wrapping onto a second line.
- **Rich Text Editor** - A draft survives rotating the device.

## [3.2.1] - 2026-09-22

### Added

- **Inbox Read Tracking** - Notification settings gain an Inbox group. Read tracking can be switched off, leaving the inbox with no New section and letting the visit clear the count the way the website does, and opening the inbox can be set to mark everything in it read.
- **Staff Filters** - A person's voiced characters and production credits can be narrowed to the titles already on your list, alongside the sort and role filters that were already there. A role only counts when it is a role in a title you have on your list.

### Changed

- **Tab Gestures** - Two quick taps on a navigation item open that tab's search from any tab, not only from the one you are already on. A single tap on the tab you are on still scrolls it back to the top, and a tap that switches tabs still restores where you left off.

### Fixed

- **Notifications Inbox** - Notifications no longer come back as new after leaving the screen or after a newer one arrives. Read state is kept on the device per account instead of being guessed from AniList's unread count on every visit, opening a row reads that row, and the server-side reset behind Mark all read is retried until AniList accepts it. A cached profile read can no longer put a count the user has already cleared back on the badge.
- **Notifications On The Website** - Reading the last unread row one at a time now clears the count on AniList too. The site counts notifications rather than marking them, so the app reports the inbox read once nothing is left unread on the device, instead of leaving everything unread on the website unless Mark read on open was switched on.
- **Media Details** - The section tabs dock flush under the app bar on tablets and other two-pane layouts, instead of floating a status bar's height below it with content showing through the gap. (#145)
- **Navigation Rail** - The rail's action slot keeps its height on tabs that publish no action, so the destinations no longer slide up or down a moment after a tab switch, and the action itself changes with the tab rather than a transition later.
- **Staff Pages** - Characters and credits keep paging while the On My List filter hides a whole page, and a tab that is still loading its next page no longer reads as empty in the meantime.

## [3.2.0] - 2026-09-20

### Added

- **Onboarding** - A first-run flow that walks through welcome, sign-in, permission set-up (notifications, battery exemption, hibernation, widget pin), personalisation, and a closing step. Wide windows split every step into two panes, an interrupted run resumes where it stopped, and the whole flow can be replayed from developer tools.
- **Openings & Endings** - Media pages list a title's openings and endings from AnimeThemes, with episode ranges scaled against what has aired, spoiler tags, artwork badges, and a full screen behind the section arrow. On wide windows a theme opens beside the list. Playback starts unmuted and letterboxed against black, and an AnimeThemes rate limit counts down instead of failing.
- **List Indicators** - Every cover surface marks whether a title is already on one of your lists: Discover rows and hero carousel, search grid and list, related and recommended media, and character, staff and studio credits. The mark is fused into the card corner and uses the list glyphs from the design file.
- **Watch Priority** - AniList's watch priority is carried through the data layer, set from the edit sheet, marked on library cards, and used to sort, group and bulk-apply across the Library. (#131)
- **Volumes & Advanced Scoring** - Manga entries track volumes read, and the edit entry sheet is rebuilt around a pinned save bar that matches the viewer's scoring system, including per-category advanced scores, and offers to finish an entry at its last episode.
- **Library Redesign** - A queue-first layout with bulk entry mutations, sort and filter folded back into the search bar, one shared layout and empty state across every list, genres and media format carried through, and open-ended runs measured against what has actually aired.
- **Discover Redesign** - The screen is a reorderable section list, with a per-tab section order, a spotlight that stays a banner on wide layouts, a timeline that opens on today, and an empty state on every rail.
- **Forum Redesign** - A scope rail in place of the five-way feed switcher, a feed picker sheet, a reorder-sections sheet, sorting by column and direction in the Library's sheet shape, a four-band thread card, a flattened comment tree behind one furniture bar, and a thread title that hands over to the app bar as it scrolls.
- **Feed Redesign** - Scope, filter and media type on one rail, a timeline grouped by day and by catch-up run, runs of one person's list updates collapsed, and new activity offered instead of reshuffling what you are reading.
- **Media Details Redesign** - The page is rebuilt around a tracking card that carries the entry note, a ranked tag cloud behind a single spoiler shutter, an even facts grid, icons back on the section tabs, and a list menu drawn to the expressive spec.
- **Character, Staff & Studio Pages** - Rebuilt on a shared person shell with banners, spoiler aliases and list totals, rows of one height, lists that grow and page in place instead of leaving for a grid, and a wide layout built on the profile's supporting pane.
- **Profile Week Breakdown** - Activity history gains a week view, and a day opens a sheet that tells its activity kinds apart and routes each row to the media or the post.
- **Colours From Artwork** - An optional toggle themes the media page from its cover art.
- **Tab Gestures** - Tap the current tab to scroll to the top, tap twice to open search, with a settings switch for the double tap.
- **Open On** - Choose which screen a cold launch opens.
- **Notifications Inbox** - Unread rows are marked, and there is a mark-all-read action.
- **Support Card** - The first launch after an update floats a card with a one-tap route to the Donate screen. Answering it either way marks the build seen, so it asks once per update and never on a fresh install.
- **Indonesian** - Indonesian joins the in-app language picker.

### Changed

- **Widgets** - All five widgets are rebuilt on RemoteViews: scrolling lists, the Weekly Calendar design restored with larger cards, the remaining four rebuilt on one shared card language, filter toggles moved into the header, and they now follow the app's theme instead of the device's.
- **Network Layer** - Rewritten around a request budget gate: errors typed from the response body rather than the status line, a priority a coroutine sets for everything it calls, background work that yields the budget to the user, identical in-flight queries joined into one, and a spent budget reported as a block with a countdown. Toasts are typed by error kind, redesigned, and their Retry actually retries.
- **Rate Limits** - A rate limit is waited out rather than shown as a failure: details, profile and library keep their skeleton and resolve themselves, and the notice stays up for the whole block.
- **Apollo Cache** - Moved to the standalone normalized cache library, with records keyed by id, per-type expiry and daily garbage collection, so the cache stops growing without bound. Cached reads now serve the details preview and reference sections.
- **Storage** - Settings measures and clears every cache the app owns, the image disk cache ceiling is halved, images and the player release memory under pressure, downloaded updates stay in the cache directory, and caches stay out of the 25 MB backup quota.
- **Edge to Edge** - The app draws edge to edge from the root, details and profile banners run under the status bar, and the details banner opens in the image viewer.
- **Posters** - One corner radius on every poster outside the library, and a poster card that puts its title below the cover in the Discover rows and the search grid.
- **Localisation** - The last hardcoded screens, the notification tray, its toasts, link cards and relative timestamps all moved into resources and read the locale observably, so messages arrive in the app's language rather than the device's. German and Arabic are complete.
- **App Icon** - The peak mark now sits on an ink ground.
- **Background Work** - The airing schedule refreshes six hourly instead of hourly, and the unused episode update worker is gone.

### Fixed

- **Empty & Failed States** - A failed request no longer reads as an empty Following feed or blanks the whole Discover screen, a refresh that returns nothing keeps the cached library, a failed page says so instead of ending the list quietly, and a failed library save is reported above the edit sheet.
- **Profile** - The own-profile load retries and names the transport failure instead of spinning forever or claiming the user is missing, the activity map scales to the width it is given, and a day's activity list matches the day AniList counted.
- **Sign-out** - Only a real token failure signs you out on a forum delete.
- **Details** - Paged grids are keyed by identity and stay in the order the API returned them, a short synopsis keeps its own height, the sort sheet scrolls to every option, and the tab count drops when AniList only reports its 500 cap.
- **Rich Text** - A newline after a `<br>` no longer draws a second line, images size the way the stylesheet does, and images from two HTML blocks stay on separate rows. A long review body renders as lazy items.
- **Statistics** - Hero stat numbers and labels fit the width they are given so translations are not cut, and the day column measures instead of pinning to 36dp. (#132)
- **Large Screens** - A detail pane lays its screen out for the pane rather than the window, profile grids size from the pane, the bulk action bar stops stretching, and fullscreen video fits the screen it is given.
- **Media Uploads** - An upload failure names what went wrong instead of blaming the file.
- **Crash** - Dropped the deprecated `onBackPressed` override.

## [3.1.0] - 2026-07-09

### Added

- **Shareable Cards** - Turn a media page, your stats, a review, your favourites, or a character/staff page into a branded card and save, copy, or share it. A full-screen customizer offers Auto/Light/Dark/AMOLED/Cover themes, Compact/Square/Story formats with a gradient frame, template variants (Poster media card, all-time Recap stats, Ranked favourites), an optional caption, and hide-score/hide-progress privacy toggles. Cards capture at a fixed resolution for a crisp WEBP export on every screen density.
- **Media Stats Tab** - A community Stats tab on media pages: rank chips, recent activity per day, airing score and watchers progression charts, and status/score distributions. Charts across details are tap-to-inspect with TalkBack summaries, and rankings, genres, tags, and the hashtag open a Discover search.
- **Characters & Staff Tabs** - The Cast/Staff rails are replaced by full paginated Characters and Staff tabs with grid/list views, role filter, server-side Relevance/Name sort, and a voice-actor language picker; VA thumbnails open the staff page. (#83)
- **Library Search & All Tab** - Category-aware search with a chip per matching list, an "All" tab that browses every status list merged, per-tab count badges, and matching across every title variant and notes. (#91)
- **Score on Library Cards** - Your score shows on Library list and grid cards.
- **App Lock** - Optional lock behind the device screen lock (biometric or PIN/pattern/password); locks on cold start and background return, and hides the recents preview on Android 13+. (#86)
- **New-Follower Notifications** - Push notifications for new followers with their own channel and toggle, deep-linking to the follower's profile.
- **Mutual / Follows-You Indicator** - Profiles badge whether a user follows you back. (#81)
- **More Languages** - The in-app language picker now lists every bundled language, adding Tamil and Russian plus the new French and Persian translations. Thanks to @Ether3566 (French) and حمید سامانی (Persian). Updated Spanish and Portuguese (Brazil) translations.

### Changed

- **Video Player Redesign** - The inline rich-text video player gains auto-hiding controls, a drag-to-seek scrubber with time labels, adaptive letterboxed framing for portrait/ultrawide clips, and an immersive fullscreen activity that survives rotation while keeping position and mute.
- **Notification Stacking & Channel Groups** - One tray entry per target that updates in place (batched actors, a social group summary, premiere alerts replacing advance ones), notification channels organized into Airing/Forum/Activity/Other groups, media moderation notes that expand in place, and the unread badge clears from any inbox entry.
- **Discover Search Results** - Endless scroll and a per-category list/grid toggle.
- **Favourites Sub-Tabs** - List views alongside grids, with objective metadata (media type and release year, staff occupation).
- **Shared-Element Motion** - Review banners morph into the detail hero, VA images morph into staff details, detail routes fade so the morphs own the motion, and Discover sections keep their morphs on the tapped card.

### Fixed

- **System Theme** - The app follows the system theme again, resolving dark mode from one source.
- **Stale Media Data** - Media details auto-refresh when stale, cover artwork updates instead of staying pinned to the old image, the Social tab and reviews stop serving stale cache, and pull-to-refresh revalidates stats and social previews.
- **Profile Activity & Heatmap** - Activity paginates by type server-side from a single footer trigger (#89), the heatmap refreshes instead of serving stale cache (#88), heatmap days no longer shift by one and the range ends at AniList's last counted day, and list-activity cards restore their header gap. (#90)
- **Library Dates & Rows** - Picked dates anchor to UTC so they don't land a day off (#85), recommend/forum media rows show the correct year, and the rewatching list uses the same cards as watching. (#80)
- **Details Navigation** - Tab and scroll position are kept when returning from a character/staff page, filtered Characters/Staff/media lists no longer stall pagination, and the app bar behaves during pull-to-refresh.
- **Splash Screen** - The cold-start splash matches dynamic color on Android 12+ and honors dark theme. (#84)
- **Discover** - The search overlay no longer re-opens on every return to the tab, and Trending hero covers land on their card when returning.
- **Links** - AniList URLs with a trailing slash route in-app.
- **Rich Text** - Rich content inside `<code>` styling wrappers parses correctly while real code keeps monospace.
- **Adaptive Layouts** - Sheets anchor to their pane on wide windows, and reviews open in the Discover detail pane.
- **Notifications Worker** - Background polling recovers from API errors instead of misclassifying them.
- **AMOLED** - Visited profiles keep pure blacks when profile-color tinting applies.
- **Staff Pages** - Voiced characters sort by character favourites, and the share sheet no longer squashes when the keyboard opens.

## [3.0.0] - 2026-06-27

### Added

- **Adaptive Large-Screen UI** - On tablets, foldables, and wide windows, AniSync reflows into a two-pane list-detail layout across Library, Discover/Search, Feed, Forum, Notifications, Settings, and Profile, with a collapsible navigation rail and a contextual FAB. The split is resizable and persists across restarts, with snap/collapse drag behavior and nested navigation inside the media-detail pane. Wide windows also gain multi-column poster, favorites, and social grids, a profile statistics dashboard, and a two-pane month calendar. Phones stay single-pane with the bottom bar per Material 3 window size classes.
- **AMOLED Theme** - A pure-black dark theme that shifts the whole surface ladder down for OLED screens.
- **Library Notes & Journal** - Your list notes now surface on the media-details screen and in the Library, alongside a dedicated searchable notes journal.
- **Document-Editor Composer** - The post and review composer is redesigned as a full-screen document editor (on phones too), with a live preview alongside the editor on wide windows.
- **Expandable Details Info** - Alternative titles, synonyms, and producers are shown as expandable info pills on media details.
- **Profile Overview Overhaul** - The Overview tab now leads with a snapshot card and an activity heatmap.
- **Friends' Notes** - See other users' list notes on their profiles and in the Following section.
- **More Translations** - New Russian and Tamil translations, plus refreshed Spanish and Portuguese (Brazil), via Weblate. Thanks to @Minfinity010 (Spanish), @anicetoclucas (Portuguese, Brazil), DarkOperation (Russian), and தமிழ்நேரம் (Tamil).

### Changed

- **Settings Redesign** - Settings are restructured into a cleaner, card-based design system with shared components and a consistent settings vocabulary.
- **Status Bar Matches Screen** - The status bar tint now matches the content below it on every screen, and content is inset below the system status bar app-wide.
- **Sticky Detail Tabs** - The media-details section tabs stick to the top and track scroll.
- **Hide Blocked Users** - Blocked users are hidden from the feed, forum, and notifications. (#77)
- **Capped Activity Cards** - Long status and message cards cap with an expand toggle and scroll more steadily.
- **Donate Reframed** - Support is reframed as no-reward tips for payment-processor compliance.

### Fixed

- **Duplicate-Key Crashes** - Library entries are deduped by media id (#72) and duplicate lazy-layout keys are fixed across multiple screens (#69, thanks @GoldRift) to stop the "Key already used" crash.
- **Rotation Refetch** - Media details, threads, and status screens serve cached entries on a configuration change instead of refetching. (#73 sort persistence included)
- **Library Sort & Manga Label** - The chosen Library sort persists across restarts (#73), and the Social tab shows "Ch" instead of "Ep" for manga progress. (#74)
- **Notes Accuracy** - The detail-page note reads from the library rather than the media cache, and clearing a note empties it instead of keeping the old text.
- **Profile Activity** - The activity feed paginates and revalidates on open, the heatmap loads on entry without a pull-to-refresh, the pagination loader renders at its default size, replies thread into the correct branch, and the cached account avatar refreshes from the own profile.
- **Rich Text** - Bold renders correctly around mentions and across tags with boundary spaces preserved, fully-fenced AniList posts and bios stay centered, and the bio editor no longer corrupts markup. Parsed rich text is cached so it no longer re-settles on scroll-back.
- **SVG Rendering** - The SVG snapshot is dropped once the live WebView has drawn, and live SVG WebViews are gated by animation cost.
- **Shared-Element Transition** - The Library-to-Details shared-element transition is smoother.
- **Library Badges** - The behind badge and airing time rotate so both stay visible.

## [2.0.0] - 2026-06-11

### Added

- **Multi-Account Support** - Sign in to multiple AniList accounts and add, switch, or remove them from the profile-header quick-switch sheet or the AniList Settings screen. Each account keeps its own library and profile cached, so switching back is instant; tokens are stored in `EncryptedSharedPreferences`.
- **All-Account Background Notifications** - The notification worker now polls every signed-in account each cycle, not just the active one. Notifications are tagged per account (showing the account name when more than one is signed in), and tapping one switches to the owning account before opening the target.
- **Forum Advanced Search & Media Discussions** - A Discover-style filtered thread search (by media, category, author, sort, and subscribed-only), a per-media Discussions section, and a dedicated media-threads screen. Create-thread can be pre-attached to a media, with caps of 3 forum and 2 media categories and a scroll-to-top FAB.
- **Translate via External Apps** - A translate action on the media synopsis, character and staff bios, and reviews hands the text to an installed translator (TranslateYou, DeepL, or Google Translate).
- **Recommendations & Review Editor on Details** - A recommendations grid with a "See all" screen, a recommend action, and a rich-text review editor to create, edit, or delete your own review.
- **New Discover Sections** - Newly Added and a Recent Reviews carousel, each with a "See all" screen; the Recent Reviews list adds sort, media, and author filters.
- **AniList Account Options Sync** - Read and edit your AniList account options (content, title language, social, activity, profile color) with a local-first model that applies edits instantly and reconciles website changes through a conflict prompt.
- **Resume Where You Left Off** - Reopens on the last-used bottom-nav tab and remembers the Library type/view, Feed scope/filter, Forum tab/category, and Discover type.
- **Activity Subscribe** - Subscribe to or unsubscribe from an activity on its detail screen.
- **Catbox Account Userhash** - An optional userhash binds Catbox uploads to your account so you can view and delete them later.
- **More Translations** - A large Spanish update plus refreshed Portuguese (Brazil) and Arabic, via Weblate. Thanks to @Minfinity010, @nubesurrealista, and @DiegoLpVn (Spanish), @anicetoclucas (Portuguese, Brazil), and @j-neko (Arabic).

### Changed

- **New App Icon & Branding** - Redesigned adaptive app icon (white background with a blue gradient emblem), refreshed notification icon, README logo, and store graphics.
- **Media Details in Tabs** - Detail sections are grouped into Overview, Characters, and Social tabs instead of one long scroll; the header and favorite/share row stay pinned, and the Characters tab hides when a title has no cast or staff.
- **Review Surfaces Redesigned** - Reworked review detail screen, sheet, and cards around one shared component set with a segmented like/dislike pill and inline helpful/score voting.
- **Rich Text & Link Cards Overhaul** - Redesigned AniList link cards for media, character, staff, and user links (cover-tinted, bounded width, accent border); SVG badges and widgets render through a hardened WebView; full-width images display at their declared width and `img align` floats text beside them.
- **AniList Settings Consolidated** - Account management merged into a single "AniList Settings" screen with Donate and Translate shortcuts; "Open in web" now opens a real browser instead of looping back into the app.
- **Profile & Feed Color Tinting** - An opt-in toggle tints a visited profile with that user's AniList profile color, and list-activity feed cards are tinted with the media's cover color.
- **Unified Activity Cards** - Status, message, and list activities render through one `ActivityCard` with consistent share and subscribe actions across feed and profile.
- **Following Cards** - Show episode progress alongside the score in one adaptive-width pill.

### Fixed

- **NSFW Leaks** - Adult media no longer appears in the feed or search when the account has "Show adult content" disabled, matching the website. (#53)
- **4-Byte Emoji Truncation** - Emoji above U+FFFF in reviews, bios, and list notes no longer silently truncate the rest of the field.
- **Search Bar Self-Reopen** - The Material 3 search bar on Library, Discover, and Forum no longer reopens itself while collapsing on older devices (API 26 / EMUI 8). (#51)
- **Duplicate-Key Crash** - Paginated review, following, profile, forum, and notification lists are deduped on append to stop the "Key already used" crash. (#56)
- **Notification Timing & Routing** - Notifications show the event time rather than the poll time; taps route to the intended target instead of the last screen; airing-notification taps now open the app.
- **Media & Video Loading** - Images and videos hosted on CDNs that bot-filter the default User-Agent (Catbox, Imgur) no longer fail with 403 or IO errors.
- **Inline AniList Links** - Inline links in posts and descriptions are now reliably clickable and open media details.
- **FAB Overlay Leak** - The floating action button on an exiting details screen no longer floats over the destination.
- **Uncropped "None" Avatar** - The profile-header avatar renders at its natural aspect ratio when the avatar shape is set to None.

## [1.8.0] - 2026-05-30

### Added

- **Weekly Airing Calendar** - New in-app screen showing the week's airing schedule, with a pill-style day selector, a "today" marker, and a jump-to-today chip.
- **In-App Sponsors Screen** - Dedicated Sponsors screen whose list is synced from GitHub Sponsors via CI.
- **Avatar Shape Customization** - Choose an avatar shape (Clover-8 leaf and others) and toggle a global profile background. A shared `UserAvatar` renders consistently across review cards, profile, and other avatar sites.
- **Library Pull-to-Refresh** - Pull-to-refresh on the Library tabs.
- **More Languages** - Added Spanish and Portuguese (Portugal) translations and refreshed Arabic, German, and Portuguese (Brazil) via Weblate.

### Changed

- **Rate-Limit Resilience** - Added a stale-while-revalidate `ResourceFetcher` primitive, cut profile/search request volume to stop rate-limit stalls, and surfaced rate-limit feedback through the toast system.
- **Detail-Push Enter Animation** - Detail screens pushed onto the stack now animate in.
- **About Screen Refresh** - Reworked About screen and open-source acknowledgements list.
- **Hide Developer Tools** - Developer Tools can be disabled/hidden from settings.

### Fixed

- FAB now stays above content during the media-details enter transition and above the bottom nav bar on Feed and Forum.
- Profile keeps its scroll position when navigating back.
- Custom lists exclude `status:*` entries; studio cover sizes are uniform.
- Clover-8 item-icon shape is preserved when the avatar shape is set to None.
- In-app notification taps route through the `NavController` instead of restarting the activity.
- Voice-actor count badge no longer clips on character screens.
- The in-app App Language sheet now lists every bundled language; it previously only offered English, German, and Arabic.

## [1.7.0] - 2026-05-15

### Added

#### Editing & Composition
- **Edit + Delete Across Posts** - Threads, thread comments, activity replies, and TextActivity status posts gain edit + delete actions, gated by authorship; delete confirms via `AlertDialog`. Backed by `SaveThread` / `SaveThreadComment` / `SaveActivityReply` / `SaveTextActivity` id-aware mutations + `DeleteThread` / `DeleteThreadComment` ops. Closes #9.
- **DM Edit + Delete from Any Profile** - Overflow menu on direct messages no longer gated by `isOwnProfile`. `canDelete` / `canEdit` derive from authorship; mod-authored messages hide delete to prevent 401 logout. `ActivityRepository.saveMessageActivity(id=...)` added. `ActivityFields` / `GetActivity` fetch `textRaw` / `rawMessage` so edits prefill with markdown.
- **RichText Bio Editor** - Profile bio editor swapped from `AlertDialog` to `RichTextInputScreen`; `GetUserProfile` now fetches `aboutRaw` so the editor round-trips markdown rather than corrupting via the rendered HTML.
- **Media Upload in Composers** - New `MediaAttachSheet` uploads images, GIFs, and videos to a configurable host (Catbox / Litterbox 1h/24h/72h / custom multipart) and inserts the AniList `img%(url)` markdown at the cursor. `MediaSizeChoice` (small / medium / large / custom px or %) drives the inserted size. Dedicated 10-minute-timeout OkHttpClient streams from content URIs via `UriRequestBody` so large files don't OOM. Closes #6.
- **IME Sticker / GIF Insert** - `RichTextScaffold` and `RichTextInputSheet` accept stickers and GIFs straight from Gboard via `contentReceiver`; uploads run in the background and surface a compact `ImeUploadStrip` (filename + animated progress + cancel) above the format bar.
- **Discard Draft Confirmation** - Composers warn before discarding unsaved drafts via `AlertDialog`; sheets are partially-expandable.
- **Forum Media Categories** - The thread compose sheet now attaches `mediaCategories` on `SaveThread` instead of inlining a markdown link; selected media render as removable chips next to forum category chips, and re-tapping in the search list removes.

#### Library & Navigation
- **Drag-to-Reorder Library Tabs** - All Library tabs reorderable with per-tab visibility toggling; visibility persists across sessions. Closes #10.
- **Per-Type Last-Tab Memory** - Library remembers the last selected tab per media type (Anime / Manga independently) and restores it on reopen. Falls back to the first visible tab if the saved tab was deleted/hidden. Closes #11.
- **Compact Nav Bar** - New `CompactNavBar` replaces M3 `NavigationBar`: floating-pill or anchored-rounded-top styles, user-toggleable label visibility with height animation, and corner-radius slider (0-36 dp). Floating-bar mode renders as a content overlay so scrollable content shows through its side margins; tab screens consume `LocalMainNavBarInset` as bottom contentPadding. `navigateSafely()` absorbs rapid taps during transitions. Parallax + scale push/pop transitions for detail screens. Closes #20.
- **Collapsing Hero Top Bar App-Wide** - Extracted `CollapsingTopBarScaffold` applied to `ReviewDetail`, `ForumCategory`, `Notifications`, `ActivityDetail`, `ThreadDetail`, `GridsScreen`, `SectionGridScreen`. Synchronous nested-scroll height updates eliminate the bar/content padding desync; collapsed title vertically aligns with action icons; expanded state stops consuming the gesture so inner `PullToRefreshBox` can still trigger refresh.

#### Search & Discover
- **Advanced Search Rebuild** - Full AniList filter parity: unified chip bar + per-filter bottom sheets, Type chip (All / Anime / Manga / Characters / Staff / Users / Studios) that overrides the screen-level Anime/Manga selector, M3-spec year-range grid (1940..current+1) replacing the dual wheel, persisted list/grid view toggle, results header with category chip strip. `IncludeExcludeChip` restyled to M3 filter-chip spec. More filters consolidated into one sheet of inline-expanding groups with a Reset action. Adult genres gated behind a settings toggle. Closes #18.
- **Discover Hero Carousel Rewrite** - From-scratch MD3-polish rewrite of the trending hero carousel.

#### Toasts & Alerts
- **Global TopAlertToast System** - Toast-based alert system (`ToastManager`, `ToastMessage`, `ToastType`, `TopAlertToast`, `TopToastHost`) replaces every Material `Snackbar` site (Feed, Forum, Library, Profile, Settings, Forum subscreens). Swipe-to-dismiss, countdown timers for retry/rate-limit, theme-aware surfaces.
- **Error Code + Countdown on Result.Error** - `Result.Error` now carries HTTP status code and countdown seconds; `NetworkUtil.safeApiCall` populates them from `ApiError` and Apollo exception types so the UI can show contextual error toasts with retry timers.

#### Crash Handling
- **In-App Crash Reporter** - `CrashReportActivity` surfaces uncaught exceptions in a themed screen with Copy-and-Exit; runs in a separate `:crash` process so it survives main app death. `AppInfo` helper formats version / Android / ABI for both bug reports and crashes. About screen gains a "Copy app info" entry. GitHub bug/feature issue templates added.

#### Details
- **Selectable Text + Long-Press Copy** - Titles, synopsis, character/staff name card, attributes wrapped in `SelectionContainer` for partial-text selection. Long-press copies the full string from non-text-selectable items (cast tile, external-link chip, voiced-character row, voice-actor card). Per-content-type `ClipData` labels (Title, Synopsis, Character name, Staff name, External link) so the OS clipboard / Gboard chip shows useful provenance. Closes #8.

#### Settings & Look-and-Feel
- **Cover Image Quality Setting** - Look-and-Feel setting (Extra Large / Large / Medium) applies app-wide without restart. `LocalCoverQuality` `CompositionLocal` flips at the root from `AppSettings.coverQuality`; library and media-details Room entities gain `coverMedium` / `coverLarge` / `coverExtraLarge` columns (auto-migration v12 -> v13).
- **Expressive Settings UI** - Modernized cards and improved search; missing search strings (`search_settings`, `clear_search`, `no_settings_found`) added.
- **Developer Tools Unlock** - Tap the About-screen version label 7x to permanently unlock Developer Tools in release builds; crash-trigger group still gated behind `BuildConfig.DEBUG`.

#### Studio & People
- **Studio Detail Screen** - New `StudioDetailsScreen` with hero, attributes, works list, fav toggle, share. VA / staff / studio stat cards clickable across Statistics, Search, Profile Favorites, MediaDetails. Room schema bump v13 -> v14 (`studioId` column on `media_details`).
- **Stats Cards Redesign** - VoiceActor / Staff cards adopt a tombstone-arch image with uppercase bold name; Studio card text-only with tertiary gradient and fixed height to stop `LazyRow` jitter; release-year histogram and donut chart shrunk so counts/years no longer wrap.

#### Localization
- **Weblate Integration** - Every UI string externalized to `strings.xml`; `app_name` references switched to placeholders to prevent translation; Weblate workflow added.

#### Branding & Typography
- **New App Icon** - Updated launcher icon, monochrome variant, notification icon, and F-Droid metadata. Resolves #12.
- **Google Sans Flex Typography** - Centralized variable-font system swaps Roboto Flex for Google Sans Flex; M3 Expressive scale; ROND 100 (fully rounded) is the new app-wide default. Glance widget layer migrated to shared role tokens.
- **Per-Category Font Axis Playground** - Developer tool: weight / width / optical-size / slant / roundness per M3 role (Display / Headline / Title / Body / Label) with an "All" shortcut. Persisted as a JSON blob in `AppSettings`.
- **Wavy Progress Indicators** - Material 3 wavy circular / linear progress variants across upload, refresh, and other progress surfaces.

### Changed
- **Unified RichText Composer Family** - Consolidated `MarkdownComposeSheet`, `MarkdownFullEditor`, `MessageComposerSheet`, and `CreateThreadScreen` into `RichText{Scaffold,InputSheet,InputScreen,FormatBar,Ops}` under `presentation/components/richtext/`. `RichTextInsertController` exposes a cursor-aware insert handle. Migrated to `TextFieldState` + `BasicTextField` for in-place mutations via `TextFieldState.edit`.
- **Composer IME Docking** - Toolbar docks to the IME via `imePadding()` (mirrored in `RichTextInputSheet` via `navigationBarsPadding() + imePadding()`); each modifier consumes only its own inset.
- **Input Max Length** - Title and body fields enforce AniList max length via `MaxLengthInputTransformation`; `canSubmit` gates on `withinMaxLength`; `ForumThreadInputScreen` title clamped via `take(TitleBounds.max)`.
- **Litterbox Duration Selector** - `LITTERBOX_1H/24H/72H` consolidated into a single `LITTERBOX` host with an expiry duration setting. Imgur uploader removed.
- **Profile Header Polish** - `RainbowDonatorBadge` / `RegularDonatorBadge` extracted to isolate animation invalidation; `joinedDate` and gradient brushes cached via `remember`; profile action buttons switched to `IconButton` variants.
- **Notifications Filter Snapshots** - `NotificationsViewModel` caches per-filter snapshots so chip switches are instant. Worker passes `typeIn` so it actually receives the configured notification types.
- **Toast Performance** - Pre-calculated `surfaceColor` / `codeBackgroundColor` on `ToastType`; `codeToTypeMap` for O(1) `fromCode`; `CountdownTimerText` extracted so only the timer recomposes; swipe animation defers state reads to draw via `graphicsLayer`; `AtomicInteger` IDs replace `UUID`; `collectAsStateWithLifecycle` for safer state collection.
- **Memory Footprint** - Coil bitmaps enforced as `RGB_565` (halves cover-art memory); ExoPlayer instances use a strict `DefaultLoadControl` capping per-video buffer at 2 MB (down from 32 MB); `CoverImage` strings deduplicated and marked `@Immutable`; `ExoPlayer.prepare()` deferred until the player attaches to the UI.
- **Main Thread Offload** - Notification scheduling and update checks moved off the main thread to `Dispatchers.IO`; `MainActivity` refactored to extract update handling into `AppUpdateHandler`; auth token parsing optimized.
- **Upload Progress Smoothing** - `UriRequestBody` chunk bumped to 256 KB with a 50 ms minimum gap between `onProgress` fires plus a guaranteed final fire on EOF; response reads bounded via `peekBody` (4 KB for URL responses, 64 KB for custom-host JSON) so a misconfigured host can't OOM the parser; `retryOnConnectionFailure` disabled on the upload client.
- **`Menu` Primitive** - M3 Expressive dropdown menu wrapper with item / divider / gap DSL covering segmented shapes, group containers, partial-width dividers, refined motion. Adopted across CharacterDetails sort field, activity-card overflow, PaletteStyle selector.

### Fixed
- **Emoji Truncation in Posts** - 4-byte UTF-8 codepoints silently truncated posts in AniList's utf8 (3-byte) MySQL column. `AniListTextEncoder.encodeForAniList` now replaces every codepoint above U+FFFF with its decimal HTML entity (e.g. `🤔` -> `&#129300;`) at the wire boundary across all seven mutation sites (forum body/title/comments, activity text/messages, profile messages); composer keeps showing raw emoji.
- **Catbox Upload Reliability** - HTTP/2 edge intermittently RST'd upload streams ("stream was reset: PROTOCOL_ERROR") and the default OkHttp UA tripped Catbox's bot filter → 412 "Invalid uploader". Pinned `Protocol.HTTP_1_1` and `AniSync/<ver> (Android <sdk>)` UA on the shared media-upload OkHttpClient; residual 412 errors map to a "switch to Litterbox" hint instead of the raw response.
- **Auth Storage Recovery** - `EncryptedSharedPreferences` AEADBadTagException (corrupt keystore on some OEMs) used to lock the user out; auth flow now detects it and recovers cleanly.
- **Deleted-Activity Deep Links** - Opening a deleted activity via notification deep link no longer hits a dead-end error screen. `ActivityRepositoryImpl` throws `ApiError.GraphQLError(404)`; `ActivityDetailViewModel` detects 404 in `load()`, shows a `TopAlertToast`, and pops via `finishedEvents`.
- **Mod-Authored DM Delete** - Deleting a moderator's message activity used to trigger a 401 logout. `ActivityFields` and `GetActivity` now fetch `moderatorRoles` on the messenger; `isAuthorMod` mapped onto `UserActivity` / `ActivityDetail`; `canDelete` guarded across `ActivityDetailScreen` / `ProfileActivitySection` / `RecentUpdatesSection`. `AuthorizationInterceptor` also refactored to extract operation name from the request body (Apollo 4.x) and detect permission errors in HTTP 200 GraphQL responses.
- **Duplicate Forum Threads** - `ForumViewModel` deduplicates threads by id when appending pages.
- **Rich-Text Image Width Crash** - Malformed AniList markdown (e.g. `img<width>(url)` with an enormous width) overflowed Compose `Constraints` (~262143 px max) and crashed the layout pass. Absolute width clamped to `MAX_RICH_IMAGE_WIDTH_DP` (3000dp); percent width clamped to `0f..1f`.
- **Memory Caches Bounded + Glance Leak** - Bounded internal caches, fixed a Glance leak, added OOM crash protection.
- **Compact Nav Bar Label Clipping** - 20 dp rounded-corner clip wrapping the bottom-nav item Column nibbled bold-Discover and other wide labels; clip dropped (no ripple to contain). Nav labels and `AnimatedTab` get `maxLines = 1, softWrap = false, overflow = Ellipsis` so long locale strings ellipsize cleanly. Arabic `nav_profile` shortened (`الملف`); missing `nav_feed` entries added for `ar` (`النشاط`) and `de` (`Feed`).
- **Compact Nav Bar M3 Alignment** - Reserve label-height padding when labels hidden; active indicator pill to 32 dp tall; item padding 12 dp top / 16 dp bottom across both nav-bar styles.
- **Discover Bottom Inset** - Dropped leftover `bottom = 80.dp` hardcoded on `DiscoverContent`'s padding; the inner `LazyColumn` already reserves space via `LocalMainNavBarInset`. Added 24 dp on top of the inset so the last row gets breathing room above the floating pill.
- **Settings Search Strings + Shape Clip** - Added missing `search_settings` / `clear_search` / `no_settings_found` strings; `MaterialShapes.Clover8Leaf` converted via `toShape()` so it works with `clip()`.
- **Search Polish** - View-mode toggle collapsed to a single icon button; year filter rebuilt to M3 year-grid spec; adult genres gated; wheel-picker edges softened.
- **Toolbar Polish** - `STATUS` filter uses `AutoMirrored` icon; `TopAppBar` colors deprecation fixed; redundant `else` branch in `ThreadDetailViewModel` removed; `onBackPressed` deprecated on `CrashReportActivity`.

## [1.6.0] - 2026-05-01

### Added

#### Feed
- **Feed Tab** - New top-level Feed tab between Discover and Forum with a Global/Following scope toggle, All/Status/List filters, Anime/Manga sub-filter, and a FAB status composer backed by `SaveTextActivity`.
- **Pinned Activities** - Activity queries now sort by `[PINNED, ID_DESC]` so pinned text activities float to the top of feeds.

#### Notifications
- **Notifications Inbox** - Dedicated inbox screen reachable from the Profile bell, with All / Airing / Status / Messages / Forum / Follows / Media filters, like-grouping per target, and inline rich-text previews.
- **Unread Badge** - Profile bell and bottom-nav Profile destination share a single `NotificationBadgeStore` driven by `Viewer.unreadNotificationCount`; nav badge collapses to a small dot when Profile is the selected destination, counts above 999 render "999+" with a pluralized TalkBack label.
- **Streaming Availability Delay** - New 0-180 minute slider that holds back airing-episode alerts until `now >= createdAt + delay`, lining notifications up with when episodes are actually watchable on slower streaming sites.

#### Social Interactions
- **"Liked by" Sheet** - Tap any like-count on an activity, activity reply, forum thread, or forum comment to open a bottom sheet listing the users who liked it. New `GetActivityLikes`, `GetActivityReplyLikes`, `GetThreadLikes`, and `GetThreadCommentLikes` queries back the four target types.
- **Tap-to-Like and Delete on Activity Cards** - Like and comment counts on feed/profile activity cards become 48dp pill buttons; tapping the heart toggles the like with optimistic flip, and an owner-only 3-dot overflow exposes Delete behind an `AlertDialog`. `ToggleActivityLike` now covers `ListActivity` (previously only `TextActivity` / `MessageActivity` were handled).
- **Following Section on Media Details** - New horizontal section listing the viewer's followed users' status, score, and progress for the current media (via `Page.mediaList(isFollowing: true)`), with color-coded status pills and a "See All" pagination sheet. Hidden when nobody followed has the media on their list.

#### Forum
- **Bidirectional Comment Paging** - `ForumRepository.findCommentPage` runs a client-side binary search over the page space (with an in-memory cache) so deep-linked comments anchor to the page that actually contains them. UI tracks `loadedPageRange` / `lastPage` / `totalComments` and exposes Load earlier (prepend), Load more (append), and Jump-to-page actions via a new `PageProgressPill` and `PageJumperBottomSheet`.
- **Client-Side Comment Sort** - AniList ignores `Page.threadComments(sort:)`, so Newest/Oldest is now applied in the repository (always fetch ascending, reverse page order and within-page rows for Newest).
- **Last-Reply Pill Targets** - "Last by USERNAME" pills on forum threads and activity cards now open the thread/activity scrolled to the latest reply via `replyCommentId` / `lastReplyId` rather than navigating to the replier's profile.

#### Tooling
- **Manual Release Workflow** - Added a manually triggered signed-release APK GitHub Actions workflow that uploads each APK as a separate versioned artifact.

### Changed
- **Activity Card Redesign** - `RecentUpdateCard` rebuilt with cover-left layout, author header, annotated status text, and a footer with last-reply pill plus reply/like stats. `ActivityPreviewCard` and `ForumThreadCard` share a new `AuthorRow` and `StatBadge` for reuse in `ProfileSocialSection`. `ListActivity` GraphQL fragment now selects `user`, so MEDIA_LIST entries carry author info.
- **Profile Refresh Parallelism** - Viewer-name lookup is skipped when the cache already has a username, and the activities query runs in parallel with favourites pagination, cutting pull-to-refresh latency.
- **Data-Layer Performance Overhaul** - `java.util.Calendar` replaced with `java.time` (5-10x faster date mapping); `LibraryDao` "smart merge" via single-pass partition + batched SQLite deletes; cached `ZoneId.systemDefault()` and `ThreadSort` lookups; reduced network round-trips in `LibraryRepository` via reused `Viewer` data and `CacheAndNetwork` policies.
- **Parser Performance** - Hoisted/compiled regex constants in `RichTextNormalizer`, `RichTextHtmlParser`, and `CharacterDescriptionParser`; chained `String.replace` calls replaced with single-pass `StringBuilder` rewriter for HTML entities and setext underlines (O(n) vs O(n²)); manual integer-based `formatScore` fast path bypasses `String.format` locale lookups.
- **Presentation Performance** - `LibraryViewModel` pre-caches sort titles and uses a direction-aware comparator to avoid full-list reversals; custom-list membership tests and sort lookups switched to `HashSet`/`HashMap` for O(1) lookups; hand-rolled `stripHtml` scan replaces regex-based stripping.
- **Markdown Composer** - New shared `MarkdownComposeSheet` replaces `ReplyBottomSheetContent` across Feed, Forum threads, and Activity detail; uses `imePadding` + `verticalScroll` so the keyboard no longer hides the input.
- **Forum Card Surface** - `ForumThreadCard` container bumped to `surfaceContainerLow` for clearer separation; `distinctBy` on thread id when concatenating paginated results fixes the "Key already used" `LazyColumn` crash.
- **Dependency Bumps** - Compose BOM (2026.03.01 -> 2026.04.01), Navigation Compose (2.9.7 -> 2.9.8), Material 3 (1.5.0-alpha17 -> alpha18), kotlinx.serialization (1.10.0 -> 1.11.0), JSoup (1.22.1 -> 1.22.2); Compose animation/runtime graduated 1.11.0-rc01 -> 1.11.0.
- **README & Screenshots** - Refreshed README with new screenshots, F-Droid version badge, and `flat`-style shields; replaced `fastlane phoneScreenshots` with the new set.

### Fixed
- **Favourite Toggle Snap-Back** - `MediaDetails` favourite heart now flips optimistically on tap and trusts the `ToggleFavourite` mutation result; the previous attempt derived state from paged `MediaConnection` membership, which mis-reported "not favourited" when the viewer had more than 25 favourites of that media type. Mutation success is now the authority; UI rolls back only on error.
- **Activity Like on Other Profiles** - Tap-to-like was gated behind an own-profile check; ungated since like is a viewer-level action against any activity (delete remains owner-only).
- **Search Overlay Navigation Loop** - Discover, Library, and user-result search Popups stayed on top of detail destinations on Android 16 (predictive back, API 36), causing tap/back events to re-push the route in a loop. Search bar state now collapses before navigation across all three entry points; `launchSingleTop` added to detail navigation.
- **Debug-Bumped Unread Count** - Server-side and debug-only unread counts now tracked in separate slots; profile resume only refreshes the server slot, so a debug bump survives until the inbox sends `resetNotificationCount=true`.
- **Inbox Subtitle Rendering** - Notification subtitles strip HTML to a plaintext two-line excerpt; embedded videos and AniList media-link cards no longer overflow the card, and empty/whitespace bodies collapse cleanly.
- **List Activity Verb** - `ListActivity` now reads `ANIME_LIST` / `MANGA_LIST` from the activity's own type field, so the verb no longer says "anime list update" when the content is a manga read.
- **Animated Avatars** - User avatars in the Following section, "Liked by" sheet, and elsewhere use `avatar.large` with `allowHardware(false)` to keep animated GIF/WebP avatars from freezing on the first frame.
- **Activity Detail for List Updates** - `GetActivity` now handles `ListActivity`, so card taps no longer hit "Unsupported activity type".

## [1.5.4] - 2026-04-24

### Changed
- Disable AGP-injected `dependenciesInfo` block (`includeInApk = false`, `includeInBundle = false`) so the upstream-signed APK on GitHub Releases passes F-Droid's reproducible-build scanner. The block embeds Play Store dependency-reporting metadata that F-Droid's scanner flags as an extra signing block.

## [1.5.3] - 2026-04-23

### Changed
- Downgrade `compileSdk` and `targetSdk` from 37 to 36 so the F-Droid buildserver can build the app. SDK Platform 37 is still in preview and is not yet in F-Droid's signed transparency log; AGP installs it to `android-37.0` but R8 looks up `android-37`, which fails. Will re-bump once SDK 37 is final.

## [1.5.2] - 2026-04-23

### Changed
- Remove `org.gradle.toolchains.foojay-resolver-convention` plugin from `settings.gradle.kts` to satisfy the F-Droid build scanner (no `jvmToolchain` calls used the resolver).

## [1.5.1] - 2026-04-22

### Added
- Fastlane metadata for F-Droid submission (title, descriptions, icon, screenshots, changelogs).

### Changed
- Release builds disable VCS info embedding for reproducibility on F-Droid.
- Remove unused `androidx.ui-text-google-fonts` dependency.

### Security
- Add `keystore.properties.example` to document the signing config without exposing credentials.

## [1.5.0] - 2026-04-20

### Added

#### Activity & Profile
- **Activity Detail Screen** - Added a dedicated activity detail route with richer activity content rendering.
- **Profile Messaging** - Added a message composer sheet for public profiles backed by AniList `SaveMessageActivity`.
- **Profile Tab Pagination** - Added pagination support for Social and Reviews tabs.
- **Profile Content Navigation** - Profile social items and reviews now open thread/comment and review detail surfaces directly.
- **Profile Pull-to-Refresh** - Added pull-to-refresh support and expanded localized profile strings.

#### Navigation & Notifications
- **Expanded Deep Link Coverage** - Added deep-link routing for user profiles, reviews, and forum comments from AniList URLs.
- **Social Activity Notifications** - Added social activity notification channel, settings toggles, and worker dispatch integration.

#### Widgets
- **Material 3 Widget Redesign** - Reworked all Glance widgets with modern card-based layouts.
- **Weekly Calendar Day Selection** - Added day-picker behavior and improved worker fetching for weekly widget data.
- **Up Next Streaming Links** - Added streaming link support in the airing schedule pipeline and Up Next widget surfaces.
- **Widget Preview Refresh** - Updated launcher/widget preview layouts to match the redesigned UI.

### Changed
- **Shared Element Coverage** - Extended shared elements across detail and grid flows and stabilized return transitions in Library/Discover.
- **Card Design Refresh** - Redesigned activity, forum, and related content cards for denser, clearer presentation.
- **Build Tooling Upgrade** - Migrated to AGP 9.1.0 with SDK 37 targets, updated KSP/Hilt toolchain, and restored AGP 9 compatible APK naming.
- **Database Schema** - Bumped Room database to version 12 with auto-migration (11 -> 12) for updated schedule data.

### Fixed
- **Rich Text Parsing** - Improved inline grouping and mixed markdown/HTML link handling in the parser.
- **Transition Stability** - Reduced shared-transition return glitches between Library/Discover and detail screens.

## [1.4.0] - 2026-04-11

### Added

#### Profile & Navigation
- **Profile System Redesign** - Expanded profile support from self-profile viewing to full public user profile support.
- **Cross-Surface User Navigation** - User entities are now tappable across Forum, Reviews, and Discover user results, and open the redesigned profile screen.
- **Public Profile Actions** - Added follow/unfollow and share actions for public profiles.
- **Profile Identity Metadata** - Added donator tier/badge, moderator roles, and account creation date in profile UI/data models.

#### Profile Content
- **Favorites Expansion** - Replaced cast-only flow with unified Favorites sections for Anime, Manga, Characters, Staff, and Studios.
- **Studios Favorites Support** - Added studio favorites through GraphQL, domain models, mappers, converters, and Room schema.
- **Status-Based Media Tabs** - Anime/Manga profile tabs now load real user lists by AniList statuses with refresh-aware caching behavior.

#### Forum
- **Deep Thread Drill-Down Navigation** - Added per-branch drill-down for deeply nested comment trees.
- **Ancestor Breadcrumb Strip** - Added folded ancestor navigation to move through focused deep-thread levels.
- **Adaptive Thread Depth Window** - Visible depth now adapts by device width while preserving drill-down state.

#### Rich Text & Parsing
- **Parser Architecture Refactor** - Split RichText parser into modular components (normalizer, HTML parser, inline parser, post-processor, models/context/utilities).
- **Parser Test Coverage** - Added dedicated parser regression test suite for markdown/HTML edge cases.
- **Typed AniList Link Preview Keys** - Migrated preview lookup to typed keys and expanded link preview fetching to include staff.

### Changed
- **Profile About Rendering** - Switched to richer HTML-based about retrieval/update flow.
- **Review Presentation** - Review cards now prefer media banners (when available) and expose user navigation interactions.
- **Statistics Score Handling** - Histogram display now aligns with AniList score format variants.
- **Database Schema** - Bumped Room database to version 11 with auto-migrations (9->10, 10->11) and schema exports.
- **SVG Media Pipeline** - Added SVG decoder support in image loading stack and related UI surfaces.
- **Localization Coverage** - Expanded string coverage in German and Arabic resources.

### Fixed
- **Profile Resume Reloading** - Prevented unnecessary profile refresh when app resumes.
- **Follow-State Consistency** - Improved correctness and refresh behavior for follow state in profile flows.
- **Markdown Recovery** - Fixed mangled markdown links and nested markdown image parsing issues.
- **Rich Text Line Breaks** - Preserved expected line breaks and tightened inline grouping behavior.
- **SVG Rendering Issues** - Fixed SVG icon/image rendering in details external-link chips and rich content contexts.
- **Layout Stability** - Reduced visual layout shifts during image/video/rich-content loading.

## [1.3.2] - 2026-04-06

### Fixed
- **Custom List Classification** - Library grouping now uses AniList `isCustomList` metadata (with a safe fallback) instead of name matching, preventing status lists like Rewatching/Rereading from being misclassified as custom lists.
- **Custom List Order Sync** - Custom list order now reconciles against API results even when the API list is empty, removing stale local ghost custom lists.

## [1.3.1] - 2026-04-06

### Fixed
- **Score Slider Color Mapping** - Normalized score color thresholds against each active score format (`POINT_3`, `POINT_5`, `POINT_10`, `POINT_10_DECIMAL`, `POINT_100`) so visual feedback now scales consistently.

## [1.3.0] - 2026-04-06

### Added

#### Library & Tracking
- **Notes and Custom Lists Editing** - Added notes and AniList custom list support across library and media details editing flows.
- **Score Format Awareness** - `EditLibraryEntrySheet` now receives and applies score format from the library context.

#### Discovery & Search
- **Enhanced Discover Search** - Improved Discover with better integrated search behavior.
- **SearchAll Integration** - Added `SearchAll` GraphQL query and unified search result modeling.

#### Media Details & Rich Content
- **Character & Staff Expansion** - Added and enhanced staff details plus richer character details with voice actor filtering.
- **Recommendations & Reviews UI** - Added recommendations and reviews sections with voting support.
- **Richer Link Cards** - AniList links now render with cover images and titles in rich text.

### Changed
- **Update Dialog Redesign** - Reworked update UX with a `ModalBottomSheet` implementation.
- **Details UI Refactors** - Simplified section structure and extracted reusable grid/item components.
- **Library Data Pipeline** - Extended GraphQL, data, and repository layers to carry notes and custom list metadata end-to-end.
- **Database Schema** - Added Room schema exports for database version 8.

### Fixed
- **Custom List Visibility Logic** - Standard lists now correctly hide `hiddenFromStatusLists` entries while preserving visibility in custom lists.
- **Entry Editing from Details FAB** - Fixed missing custom list context when opening `EditLibraryEntrySheet` from media details.
- **Staff/Character Navigation & Links** - Fixed deep links, visibility, sharing, and related navigation issues.
- **Rich Text Image Width Parsing** - Correctly handles AniList hash-prefixed width image syntax.

---

## [1.2.0] - 2026-03-30

### Added

#### Library & Custom Lists
- **Custom Lists Integration** - Full support for creating, syncing, and managing custom AniList library lists.
- **Type-Specific Preferences** - Separate list ordering and visibility preferences for your Anime and Manga lists.

#### Media Viewing
- **Immersive Image Viewer** - New fullscreen image viewer supporting pinch-to-zoom, double-tap-to-zoom, panning, and swiping through galleries.
- **Image Downloads** - Added ability to download images directly to the device's Downloads folder.
- **Custom Video Player** - Built a custom Material 3 Expressive UI over ExoPlayer with smooth seeking and full playback controls.
- **ExoPlayer Caching** - Reuses ExoPlayer instances during scrolling for buttery smooth performance.

#### Navigation & Integration
- **In-App Deep Linking** - AniList URLs for anime, manga, characters, and forum threads now open natively in the app instead of an external browser.

#### Social & Forums
- **Social Notifications** - Push notifications for forum replies, mentions, comment/thread likes, and thread subscriptions.
- **Granular Settings** - Redesigned settings to exactly control which types of social notifications you receive.
- **Performance Improvements** - Re-engineered complex thread rendering to flatten comment trees, drastically improving scrolling performance.
- **Enhanced Thread Parsing** - Parses native `@User` mentions to properly reconstruct "flat" AniList threads into a Reddit-style comment tree.
- **Improved UI & Animations** - Added organic curved lines for comment tracking, animated scroll-to highlighted comments.

### Changed
- **Centralized Errors & Rate Limiting** - A robust networking system that properly handles 429 Rate Limits, 401 Unauthorized errors (with re-auth prompts), network drops, and GraphQL-level structural errors across all repositories.
- **Html/Markdown Parsing** - Overhauled the underlying `RichTextParser` to fully support recursive structures like nested blockquotes, custom tables, inline images, code blocks, and spoilers without visual glitches.
- **Media Thumbnails** - Explicit cache policies logic for better UI performance out-of-the-box.

## [1.1.0] - 2026-03-01

### Added

#### Forum
- **Forum Hub** - New "Forum" tab in main navigation with three feeds: Overview, Recent, and New
- **Thread Browsing** - Browse threads by category with horizontally scrollable category chips
- **Thread Detail** - Full thread view with nested comment rendering (up to 3 levels deep), Reddit-style colored nesting lines, and OP badges
- **Thread Creation** - Compose new threads with category selection, markdown preview toggle, character counter, and unsaved-changes confirmation dialog
- **Comment Replies** - Reply to threads and comments via bottom sheet with markdown formatting toolbar (bold, italic, strikethrough, code, links, spoilers) and preview toggle
- **Thread Search** - Debounced search across forum threads with immersive full-screen search bar
- **Thread Saving (Bookmarks)** - Save threads locally for offline access; "Saved" feed displays bookmarked threads from local database
- **Thread Subscriptions** - Subscribe/unsubscribe to threads via the AniList API; "Subscribed" feed for followed threads
- **Comment Sorting** - Sort comments by Newest or Oldest
- **Thread Sharing** - Share thread URLs directly from the detail screen
- **Comment Collapsing** - Collapse/expand comment sub-trees with descendant count
- **Inline Images** - Parse and render `img###(url)`, `![alt](url)`, and `<img>` syntaxes with fullscreen pinch-to-zoom viewer
- **Flat Reply Parsing** - Reconstruct comment trees from `@Username` mention-based replies
- **Rich Markdown/HTML Parser** - Comprehensive parser supporting headers, lists, blockquotes, horizontal rules, inline code, spoilers, alignment wrappers, and HTML entities (named and numeric)
- **Empty States** - Dedicated empty state screens for no threads, no comments, and no search results, each with contextual actions
- **Pull-to-Refresh** - Pull-to-refresh on Forum Hub, Category, and Thread Detail screens
- **Staggered Animations** - Animated entry for headers, chips, and list items across all forum screens
- **Optimistic Updates** - Instant UI feedback for liking, saving, and subscribing actions

#### In-App Updates
- **Update Manager** - New `UpdateManager` singleton centralizing update logic (check, download, install) with `StateFlow`-based state management
- **Background Update Checks** - Periodic checks every 6 hours via `UpdateCheckWorker` with notification when a new version is available
- **Automatic Launch Check** - App checks for updates on startup
- **Update Dialog** - Reusable composable showing release notes, download progress, and install prompts
- **Atomic Downloads** - Downloads write to `.tmp` file and rename on success to prevent partial installs
- **Unknown Sources Flow** - Handles "Install from Unknown Sources" permission on Android O+

#### Developer Tools (Debug Builds Only)
- **Developer Tools Screen** - Consolidated debug utilities accessible from Settings
- **Update Debug** - Force update check or simulate available update
- **Build Information** - Display version, build type, flavor, and other build details

### Changed
- **Haptic Feedback** - Replaced custom `HapticFeedbackHelper` with Compose's `HapticFeedback` API, then added a robust 4-tier fallback chain for reliable haptics across devices and API levels (including Samsung One UI Core)
- **`HtmlText` Component** - Moved from `forum` package to shared `components` package; migrated to modern `Text` with `LinkAnnotation`
- **Hilt ViewModels** - Switched to `hiltViewModel()` from deprecated `hiltNavigation.compose.hiltViewModel()`
- **RTL Support** - Use `Icons.AutoMirrored.Filled.Reply` for proper LTR/RTL layout
- **Forum Thread Cards** - Redesigned with modern layout, media thumbnails, last reply info, and pinned/locked indicators
- **Timestamp Formatting** - More granular relative timestamps (e.g., "2w ago")
- **Database Schema** - Squashed intermediate migrations (v4/v5/v6) into a single v3 -> v4 auto-migration for clean upgrade path
- **CI Workflow** - Use PAT for release notes generation

### Fixed
- **`EditLibraryEntrySheet`** - Sheet now automatically closes after saving an entry
- **Animated Favorite Button** - Fixed size to prevent layout shifts during sparkle animation
- **VIBRATE Permission** - Removed; haptic feedback now delegated to Android system

### Removed
- **`UpdateUtil.kt`** - Replaced by the new `UpdateManager`
- **`ForumCategoryScreen`** (legacy) - Replaced by the new integrated forum UI
- **Notification Debug Section** - Moved from `NotificationsScreen` to `DeveloperToolsScreen`

---

## [1.0.1] - 2026-02-22

### Added
- Initial documentation suite with Mermaid diagrams
- Room database migration infrastructure
- Schema export for migration testing

### Changed
- Reset database version to 1 for clean migration path
- Enabled Room schema export for version tracking

### Fixed
- Custom seed color `Color(0x00000000)` (transparent black) was incorrectly treated as "no color set" due to 0-value collision in `AppSettings`
- Orphaned palette state when clearing custom seed color while `selectedPaletteId` is `"custom"` -- now auto-resets to `"dynamic"`
- `PaletteStyleSelector` could be interacted with in disabled contexts -- added `enabled` parameter gating expand and input
- Dynamic palette preview in `ColorSchemeSelector` ignored dark mode -- now uses `dynamicDarkColorScheme`/`dynamicLightColorScheme` on Android 12+
- Color picker hue slider state lost on configuration change -- changed from `remember` to `rememberSaveable`
- Dynamic palette option was shown on pre-Android 12 devices where it is unsupported -- now filtered out
- Orphaned palette state when device conditions change (e.g., restored backup from Android 12+ device to pre-12) -- added `LaunchedEffect` auto-reset
- `PaletteStyleSelector` was interactive when Dynamic palette was selected (palette style has no effect on dynamic colors) -- now disabled
- `getTitleLanguageLabel()` and `getTitleLanguageExample()` in `LookAndFeelScreen` were unnecessarily public -- made `private`

### Removed
- Legacy migration code (MIGRATION_12_13)

---

## [1.0.0] - YYYY-MM-DD

### Added

#### Core Features
- **Library Management** - Track anime/manga with progress, scores, notes
- **Status Tracking** - Watching, Planning, Completed, Dropped, Paused
- **AniList Sync** - Full synchronization with AniList.co account
- **Offline Support** - Full functionality without internet connection

#### Discovery
- **Trending** - Browse currently trending anime
- **Popular This Season** - See what's popular this season
- **Upcoming Releases** - Discover upcoming anime
- **Advanced Search** - Search with genre, year, format filters

#### Media Details
- **Comprehensive Info** - Synopsis, genres, studios, airing info
- **Characters & Voice Actors** - Character details with VA information
- **Related Media** - Sequels, prequels, side stories
- **Streaming Links** - Direct links to streaming platforms

#### Home Screen Widgets
- **Up Next Widget** - Upcoming episodes with countdown timers
- **Airing Today Widget** - Timeline view of today's episodes
- **Weekly Calendar Widget** - 7-day anime schedule overview
- **Trending Widget** - Top trending anime grid

#### Notifications
- **Watching Alerts** - Notifications for new episodes
- **Planning Alerts** - Know when planned shows premiere
- **Upcoming Alerts** - Two-tier system (12h and 2h before)
- **Configurable** - Enable/disable per notification type

#### User Experience
- **Material 3 Design** - Modern Material You theming
- **Dynamic Colors** - Adapts to system wallpaper colors
- **Dark Mode** - Full dark theme support
- **Smooth Animations** - Polished transitions and effects

### Technical
- Kotlin 2.2 with Jetpack Compose
- MVVM + Clean Architecture
- Hilt dependency injection
- Apollo GraphQL 4.x
- Room database with KSP
- WorkManager for background tasks
- Jetpack Glance for widgets

---

## Version History Template

When releasing a new version, copy this template:

```markdown
## [X.Y.Z] - YYYY-MM-DD

### Added
- New features

### Changed
- Changes to existing functionality

### Deprecated
- Features to be removed in future versions

### Removed
- Features removed in this release

### Fixed
- Bug fixes

### Security
- Security-related changes
```

---

## Categories Explained

- **Added** - New features
- **Changed** - Changes to existing functionality
- **Deprecated** - Features that will be removed in future versions
- **Removed** - Features removed in this release
- **Fixed** - Bug fixes
- **Security** - Vulnerability fixes

---

## Release Checklist

Before tagging a release:

- [ ] Update version in `app/build.gradle.kts`
- [ ] Update this CHANGELOG
- [ ] Run full test suite
- [ ] Build release APK/AAB
- [ ] Test on multiple devices
- [ ] Update screenshots (if UI changed)
- [ ] Create GitHub release with notes

---

## Links

- [GitHub Releases](https://github.com/Marco-9456/AniSync/releases)
- [Issue Tracker](https://github.com/Marco-9456/AniSync/issues)
- [Contributing Guide](CONTRIBUTING.md)
