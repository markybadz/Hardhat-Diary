# Google Play: everything to copy into Play Console

Copy each block as it is. Where it says YOU DECIDE, only you can answer.

## Store listing text
**App name** (30 max, 23 used): `Hardhat Diary: Site Log`

**Short description** (80 max, 72 used):
`Daily site diary, stamped photos, issues and PDF reports. Works offline.`

**Full description** (4000 max):
```
Hardhat Diary is a simple site diary for construction projects of any kind. Record the day on site in a minute, take photos stamped with the date, time and GPS position, track issues, and send a clean PDF report. It works fully offline, so a weak signal never stops you.

DAILY SITE DIARY
- Date, weather, workers on site, work done, equipment, notes and delays
- Fill the weather from your phone's GPS location with one tap (needs internet; you can always type it yourself)
- Dictate notes by voice in many languages
- Record a meeting or toolbox talk and transcribe it on the phone (one-time download of about 111 MB)

STAMPED PHOTOS
- Photos carry the date, time and GPS position
- The original photo is kept untouched
- Add pictures from your gallery; they show the date stored in the file, or "date not recorded"
- Add photos to diary entries, issues and inspections

ISSUES AND PUNCH LIST
- Priority, responsible party, due date and overdue flags
- Raise an issue straight from a failed inspection item
- 5 Whys and fishbone diagram for finding root causes

INSPECTIONS
- Ready checklists for safety, quality, indoor air quality, waste and environment, and handover
- Mark each item compliant, non-compliant, N/A or not inspected

PROJECT REGISTERS
- RFIs, risks (probability times impact), change log and milestone progress
- A live overview calculated from your own records
- RACI responsibility matrix
- Ready-made minutes of meeting with PDF export
- Tracker of every open action, issue, RFI, change, risk and milestone
- Short built-in project management guidelines

PDF REPORTS AND BACKUP
- Weekly and full reports on A4 or US Letter, ready to print or share
- Backup everything, photos included, to a ZIP and restore it later
- CSV export for spreadsheets

PRIVATE BY DESIGN
- No account and no ads. Your records stay on your phone
- Metric and imperial units, light and dark theme

Hardhat Diary is a record-keeping tool. Photo stamps and file checksums help you keep records but are not tamper-proof legal evidence.

Weather data: MET Norway (CC BY 4.0).
```

**Category:** Business. **Tags:** pick 2 to 5 that Play offers (for example Business, Productivity).
**Contact email:** `mark.badiola.photos@gmail.com` (shown publicly on the store page; you chose it). **Website:** optional.
**Privacy policy URL:** `https://markybadz.github.io/Hardhat-Diary/privacy.html` (works after you turn on GitHub Pages, see the upload guide).

## Graphics (in `docs/play-assets/`)
- App icon: `icon-512.png` (512 x 512 PNG)
- Feature graphic: `feature-graphic-1024x500.png`
- Phone screenshots: at least 2, best 4 to 8 (JPEG or PNG, no transparency, each side 320 to 3840 px, long side at most twice the short side). **Take these on your phone**, because I could not run the app on a real phone. Good ones: Overview, a diary entry with photos, Issues list, a PDF report page, dark theme.

## App content (Policy > App content)
| Form | Answer |
|---|---|
| Privacy policy | the URL above |
| App access | All functionality available without login or special access |
| Ads | No, the app does not contain ads |
| Content rating | Fill in the questionnaire, category "Utility, productivity, communication, or other". Answer **No** to every question (violence, sex, drugs, gambling, user-generated content shared with others, sharing location with other users, purchases). Expected result: Everyone / PEGI 3 |
| Target audience | **18 and over** only. Not designed for children |
| Government app | No |
| Financial features | None |
| Health | None |
| News app | No |
| Data safety | See below |

## Data safety answers (Policy > App content > Data safety)
Google counts data as "collected" only when your app sends it off the phone. Photos, diary text and the database never leave the phone. Two things do go through other services:

1. **Location.** When the user taps the weather button, the position (about 11 m precision) goes to MET Norway to get the weather. Declare it:
   - Does the app collect or share user data? **Yes**
   - Data type: **Location > Precise location**
   - Collected: **Yes**. Shared: **Yes** (with MET Norway, a weather provider). This is the cautious answer, so nothing can be called hidden.
   - Is this data processed ephemerally? Not by us, so **No**
   - Required or optional: **Optional** (the user can turn it down or type the weather)
   - Purpose: **App functionality**
2. **Audio.** Recordings and transcripts stay on the phone, and dictation is performed by Android's own speech service, so you do not declare audio as collected. Both are explained in the privacy policy.

Other answers: data encrypted in transit **Yes** (HTTPS). Users can request deletion: the app keeps nothing on a server, so choose **No** and the text of the privacy policy explains that nothing is held. Nothing else is collected: no personal info, no financial info, no contacts, no photos or files sent off the phone, no device IDs, no analytics.

*This is my reading of Google's current rules, not legal advice. If you add ads, analytics, accounts or cloud features later, the answers must change.*

## Permission explanations (if Play asks)
| Permission | Why |
|---|---|
| Location (foreground only, fine and coarse) | Stamps the GPS position on photos and fills in the local weather when the user taps the button. Never used in the background |
| Microphone | Records audio when the user taps Start recording (kept on the phone), and is used by Android's speech recognition when the user taps Dictate |
| Internet | To look up the weather from MET Norway when the user taps the weather button, and to download the speech model once. The app works offline otherwise |
| Camera | Not requested. Photos are taken with the phone's own camera app |

None of these needs a special Permissions Declaration form.
