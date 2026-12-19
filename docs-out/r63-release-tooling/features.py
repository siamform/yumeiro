"""Copy + layout for the Yumeiro 2.7.2 (r63, beta) slides used by the promo video. shots: (kind, form, capture name);
kind is phone | land | tv. Captures: real_<form>_<name>.png, taken from the r63 CI device-check runs (dark theme):
player 50497502118 (profile journey), YouTube + websites 50494010340, Show videos from 50492197160, library 50497542036,
manga 50497561114, TV 50499820832. Every claim matches the v2.7.2 entry in CHANGELOG.md; keep them in step.
credit: third-party or test content visible in the capture (shown small on the slide)."""

POSTERS = "Poster art belongs to its owners: shown as the app displays its built-in catalogue"
TEST_SRC = "The sources named \"R62 Fake\" are the device test's 400 test sources, not real extensions"
TEST_CLIP = "Test clip made for the device test"
TEST_YT = "Local test video (\"Yu R62 sizes\") served to the device test; posters behind belong to their owners"
TEST_MANGA = "Test page drawn by the device test, translated offline with Google ML Kit"

FEATURES = [
    dict(id="hero", kicker="Yumeiro 2.7.2 beta", title="Stays open.\nPlays on.", tsize=64, glyph="夢",
         body="An update about stability: long playback no longer closes the app, on phones and on Android TV.",
         bullets=["Each fix failed before and passes after, on device tests", "Phone API 36, low-memory API 33, TV 7 and 14"],
         shots=[("tv", "tv", "home"), ("phone", "phone", "player")], credit=POSTERS),
    dict(id="stability", kicker="Stability", title="No more closing\nduring playback.", glyph="穏",
         body="Web pages stop drawing while the player covers them, a crashed page renderer only reloads its page, and memory is freed early when it runs high.",
         bullets=["When Android ends the app, the next start says why", "Bug report saves one structured file"],
         shots=[("phone", "phone", "player")], credit=TEST_CLIP),
    dict(id="youtube", kicker="YouTube downloads", title="The real size,\nbefore you save.", glyph="量",
         body="AV1 is offered on Android 10 and newer, and the size updates when you change the codec. Audio-only choices show their own size.",
         bullets=["AV1 + AAC: 66 MB at 1080p", "Audio only: 9 MB"],
         shots=[("phone", "phone", "yt_av1"), ("phone", "phone", "yt_audio")], credit=TEST_YT),
    dict(id="websites", kicker="Websites as sources", title="Checked when\nyou add it.", glyph="網",
         body="A website is checked before it is saved: it must open, list titles, search, open a title page and show a player. If it fails, you see why.",
         bullets=["One engine for every site", "Referer and Origin kept on every request"],
         shots=[("tv", "tv", "web_check"), ("phone", "phone", "web_check")]),
    dict(id="profiles", kicker="Profiles", title="Every source,\non every profile.", glyph="個",
         body="\"Show videos from\" lists every installed source on every profile. It used to show five on some profiles.",
         bullets=["401 of 401 in the test, phone and TV", "Each profile keeps its own sign-ins and history"],
         shots=[("tv", "tv", "show_p2"), ("phone", "phone", "show_p2")], credit=TEST_SRC),
    dict(id="library", kicker="Library", title="Your titles,\nyour way.", glyph="庫",
         body="My titles has category tabs, and you can hide episodes in a title and bring them back with one tap.",
         bullets=["Offline videos start and seek faster"],
         shots=[("phone", "phone", "lib_categories"), ("phone", "phone", "lib_hidden")]),
    dict(id="manga", kicker="Manga translation", title="Read it in\nyour language.", glyph="訳",
         body="Translate pages offline with Google ML Kit, or online with your own free key. Only the text found on the page is sent, never the image.",
         bullets=["Text style with a live preview", "Switch between original and translation"],
         shots=[("phone", "phone", "manga_tl")], credit=TEST_MANGA),
]
