# Prybar by Kite

A free app for iPhone and Android that shows how well your phone would resist being forced open, and what to improve.

1. It reads the phone's model, software version and the settings it can see.
2. It asks up to three quick questions about what it can't see.
3. It gives two ratings: one for the phone switched off, one for it locked.
4. It shows what to fix, how, and the public source behind every rating.

It also has:

- **Travel:** short checklists for a border, a protest or a repair shop, and the steps to switch your phone off fast.
- **Passcode clock:** how long every code of a given length would take to try. It never asks for your code.
- **Panic button:** the quickest way to restart your phone. No normal app can restart a phone itself, so Prybar shows you how to set it up.
- **What changed:** after "Update list", whether anything new is about your phone.

Prybar has no break-in code, no servers, no accounts and no tracking. Your details and answers stay in memory and are gone when you close the app. It only goes online when you press "Update list", and sends nothing about your phone.

**What it can't promise:** companies that break into phones keep their best tools secret. The best rating is "No publicly known way in", with a date.

![Four Prybar screens: the start, a rating, the steps to switch the phone off, and the passcode clock](docs/first-look.png)

This is an early test version. It has only been tried on simulated phones so far.

## For developers

- `core/` the rating rules and their tests
- `shared/` the screens, and the code that reads each kind of phone
- `app/` the Android app
- `iosApp/` the iPhone app (`cd iosApp && xcodegen`, then open `Prybar.xcodeproj`)
- `shared/src/commonMain/composeResources/files/known-risks.json` the list of known risks

Build with Java 17: `./gradlew :core:jvmTest :app:assembleDebug`.

To change a rating, edit `known-risks.json` and its `date`. Every entry needs a public source, and the tests check the whole list. A change on `main` reaches the app when somebody presses "Update list".

The Instrument Sans font is under the SIL Open Font License (`licenses/`). The certificates in the attestation tests are from Google's [keyattestation](https://github.com/android/keyattestation) (Apache 2.0, `licenses/`).

## Licence

Prybar is free software under the [GNU GPL v3.0](LICENSE). You can use, change and share it, and versions you share must stay open source too.
