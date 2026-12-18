# שנים מקרא ואחד תרגום (flip phone)

Native Android app, Android 5+, d-pad and keypad only, works offline.

## Build from a tablet
1. Make a new GitHub repository.
2. Add file > Upload files: upload `shnayim-mikra.zip` as it is. Commit.
3. Add file > Create new file. Name it `.github/workflows/build.yml`, paste in build.yml. Commit.
4. Actions tab: wait for the green check, open the run, download `shnayim-mikra-apk`.
   It is a zip; the APK is inside.

## Keys
| Key | Action |
|---|---|
| Down / Up | Next / previous (long pesukim scroll first) |
| Left / Right | Next / previous aliyah |
| 1-7 | Jump to aliyah |
| 8 | Haftarah |
| 9 / 0 | Smaller / bigger text |
| OK or right soft key | Rashi for this pasuk |
| * | Shnayim Mikra view / study view |
| # | Show or hide the top bar |
| Left soft key or Menu | Options |

Options also has Theme (Light, Dark, Sepia), Font, Haftarah minhag, Help and Screen info.

Progress (green) counts only in Shnayim Mikra view, when you press Down past a line.
V'Zot HaBracha is split into 7 study sections, not the Simchat Torah aliyot.

## Haftarah
Three minhagim, chosen in Options: Ashkenaz (default), Sefard and Chabad. Shabbos Chanukah, Rosh Chodesh, Machar Chodesh,
the four parshiyos, HaGadol and Shuvah are applied automatically. Not covered: Yom Tov and Chol HaMoed
readings, and Purim Meshulash in Yerushalayim.

## Credits
Text: Sefaria (the build log shows each version used; check its license before sharing the app).
Schedule: Hebcal. Haftarah minhagim: opentorah (Apache 2.0, tools/LICENSE-opentorah.txt).
Fonts: Cardo, Liberation and Ezra SIL (SIL OFL), FreeSerif (GNU FreeFont, GPL with font exception).
The signing key in app/debug.keystore is for personal sideloading only.
