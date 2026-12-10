# KRÉTA API notes (what KretaKit implements)

Compiled Dec 2026 from source code of the maintained open-source clients — Firka (`QwIT-Development/firka`, mirror of git.firka.app, v1.2.0: `kreta_api/lib/src/endpoints.dart`, `firka/lib/api/token_grant.dart`, `kreta_client.dart`), `hun0r/e-kreta-hun0r-2.0` (2.0.13, Apr 2026, headless login), refilc (fork `Pacuka/naplo`, original repo is gone), `blazsmaster/kreta.js` (legacy login only). Nothing here was verified live (KRÉTA blocks non-HU IPs); all fixtures in `KretaKit/Tests/KretaKitTests/Fixtures` are fake.

## Login: OAuth2 authorization code + PKCE (S256)
* IdP: `https://idp.e-kreta.hu`
* `client_id=kreta-ellenorzo-student-mobile-android` (what KRETEN/Firka send today; the older `…-mobile-ios` id is no longer used here), `redirect_uri=https://mobil.e-kreta.hu/ellenorzo-student/prod/oauthredirect`
* `scope=openid email offline_access kreta-ellenorzo-webapi.public kreta-eugyintezes-webapi.public kreta-fileservice-webapi.public kreta-mobile-global-webapi.public kreta-dkt-webapi.public kreta-ier-webapi.public`
* **Hosted page (what maintained clients do now):** open `GET /Account/Login?ReturnUrl=<urlencoded /connect/authorize/callback?redirect_uri…&client_id…&response_type=code&prompt=login&state…&nonce…&scope…&code_challenge…&code_challenge_method=S256&suppressed_prompt=login[&login_hint=<user>][&institute_code=<code>]>` in a web view, let the user log in, cancel the navigation to `redirect_uri?code=…&state=…`, check `state`, then do step 4 below.
* Headless steps (one cookie jar), kept as Kréta+'s first try because they allow silent re-login:
  1. `GET /Account/Login?ReturnUrl=<urlencoded /connect/authorize/callback?...>` → parse `__RequestVerificationToken`.
  2. `POST /account/login` (form: `ReturnUrl`, `IsTemporaryLogin=False`, `UserName`, `Password`, `InstituteCode`, `loginType=InstituteLogin`, `__RequestVerificationToken`), no redirect following.
  3. `GET /connect/authorize/callback?<same query>` no redirect following → `Location: …/oauthredirect?code=…`.
  4. `POST /connect/token` form `code, code_verifier, redirect_uri, client_id, grant_type=authorization_code`.
* Token response: `{id_token, access_token, expires_in, token_type, refresh_token, scope}`. Errors: 400/401 `{"error":"invalid_grant"}`.

## Refresh
`POST /connect/token` form `institute_code, refresh_token, grant_type=refresh_token, client_id`. Refresh tokens **rotate** — the new one must be persisted before anything else happens (Kréta+ writes it to the Keychain before returning the access token).

## API
* Base `https://{instituteCode}.e-kreta.hu/ellenorzo/v3/sajat/`; headers `Authorization: Bearer`, `apiKey: 21ff6c25-d1da-4a68-a811-c881a6057463`, `User-Agent: eKretaStudent/264745 CFNetwork/1494.0.7 Darwin/23.4.0`.
* `TanuloAdatlap`, `Ertekelesek`, `OrarendElemek?datumTol=yyyy-MM-dd&datumIg=…` (< 30 days, 14-day chunks), `BejelentettSzamonkeresek`, `HaziFeladatok?datumTol=`, `Mulasztasok`, `Feljegyzesek`, `OsztalyCsoportok`, `Ertekelesek/Atlagok/OsztalyAtlagok?oktatasiNevelesiFeladatUid=`, `Intezmenyek/TanevRendjeElemek`.
* Messages: `https://eugyintezes.e-kreta.hu/api/v1/kommunikacio/postaladaelemek/sajat` and `/postaladaelemek/{azonosito}` (body in `uzenet.szoveg`).
* School list: `GET https://kretaglobalapi.e-kreta.hu/intezmenyek/kreta/publikus` (public, no API key; used by current clients such as KRETEN). Rows carry `instituteCode`/`InstituteCode`, `name`, `city`. The old `GET https://kretaglobalmobileapi2.ekreta.hu/api/v3/Institute` (header `apiKey: 7856d350-…`) now answers 404 and is kept only as a fallback.
* Data is only served for the **current school year** (TanevUid); older years are only available from Kréta+'s own cache.
