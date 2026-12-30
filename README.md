# Description

This project contains the Kotlin code for the Android App Revive. The app is basically a diary and a dream diary with a search function and a photos function.
I started this project to learn programming Android apps and Kotlin. 

# Setup

1. Install Git
2. Install Android Studio
3. Clone this Git repository
4. Open Android Studio and open the downloaded Git repository
5. Create a virtual device (Google Pixel 7, Android 15, API 35) and run it
6. Hit `ALT` + `Shift` + `F10` to install and run the app on the virtual device

# Google Drive diary import

The app imports Google Docs directly as plain text and replaces the corresponding local diary. The selected Google Docs are stored separately for the normal diary and the dream diary. To set up Drive access:

1. In Google Cloud Console, enable the Google Drive API for a project and configure the OAuth consent screen. For personal testing, add the Google account used on the device as a test user.
2. Create an **Android** OAuth client using the application ID `com.example.revive` and the SHA-1 fingerprint reported for the build variant by `./gradlew signingReport`.
3. Run the app and choose **Google-Docs für Tagebuch auswählen** or **Google-Docs für Traumtagebuch auswählen** once. Select the Docs to import; later **Tagebuch aktualisieren** and **Traumtagebuch aktualisieren** actions refresh those selections and overwrite the local copies.

The app requests the `drive.readonly` OAuth scope. This scope permits reading all files in the connected Drive; Revive only lists Google Docs and exports the documents selected for a diary. Google classifies this as a restricted scope, so public distribution can require OAuth verification. Drive's Docs export API also limits each exported document to 10 MB.

# Daily reminder

Revive schedules a reminder for 17:00 local time if the app has not been opened that day. Android 13 and later require notification permission. On Android 12 and later, Revive offers the **Alarms & reminders** special access for more punctual delivery; if declined, it falls back to an inexact alarm that Android may delay. The alarm is restored after device restart and adjusted after system time or time-zone changes.

# Contributing

Take a look at the issues in this repository and assign them at your will. If you want to implement larger features, do this on a feature branch.

When commiting use the following style for the Git commit messages:

```PREFIX: Description of change and why```

Prefixes are:

| Prefix   | Description |
| -------- | ------- |
| feat  | a new feature  |
| fix |  a bug fix     |
| docs | create/update documentation or comments |
| refactor    |   refactoring or formatting the code |
| chore   | code maintenance, i.e., updating package versions or dependencies    |
| style    |  feature and updates related to styling   |
| test    |  adding new tests, refactoring tests  |
| perf    |  code improved in terms of processing performance  |
| wip | for work in progress, PLEASE USE RARELY! |


# License

Revive © 2019 by Chris-Gabriel Islam is licensed under CC0 1.0 Universal.

