# Submission checklist (due Monday Dec 21, 2026, 11:59 PM)

Form: https://forms.gle/P36KcZGN6ietADws5

## A. Finish setup (about 20 min)
- [x] **Google Sign-In:** Google Cloud Console → APIs & Services → Credentials → OAuth client ID (Web). Authorized JavaScript origin: `http://localhost:5173`. Put the Client ID in `backend/.env` (`GOOGLE_CLIENT_ID`) and `frontend/.env` (`VITE_GOOGLE_CLIENT_ID`). Add your Gmail as a test user on the OAuth consent screen.
- [x] **EmailJS:** create an account, connect a Gmail service, and create a template using the variables in the README. Then go to Account → Security → tick "Allow EmailJS API for non-browser applications". Put the 4 values in `backend/.env`.
- [x] Restart the backend. The dashboard yellow "EmailJS not configured" banner should be gone.
- [x] Give one customer your Gmail address (Customers → Edit).
- [x] Do one dry run of the core flow and check that the email arrives.

## B. Pitch deck
- [ ] Rebuild with your section: `python3 docs/pitch-deck/build_deck.py <SECTION>`
- [ ] Open `docs/pitch-deck/LSMS-Godinez-AntoineFederico-<SECTION>-PitchDeck.pdf` and check all 15 slides.
- [ ] If your instructor expects a different name format (e.g. no "LSMS-" prefix), rename the file.

## C. Videos (see `docs/VIDEO_SCRIPTS.md`)
- [ ] `…-Presentation.mp4`: 5–7 min, face visible the whole time, includes decision / alternative / trade-off
- [ ] `…-Demo-User.mp4`: 5–8 min, no code. Each role, both integrations, a validation error, a blocked access attempt, external failure with the rest still working
- [ ] `…-Demo-Code.mp4`: 8–12 min. One action traced UI → Network → Controller → Service → Client → mapping → DB → config
- [ ] Watch each one back: no password, key, token, `.env`, or Authorization header visible

## D. Upload and submit
- [ ] Upload the PDF + 3 MP4s to Google Drive.
- [ ] For each file: Share → General access → **Anyone with the link → Viewer**.
- [ ] Open each link in a private window to confirm it opens without signing in.
- [ ] Paste the 4 links into the form and submit before **11:59 PM**.

## E. Optional
- [ ] Push branch `feature/spring-react-final` and open a PR into `main` (the repo link may be useful to the instructor).
- [ ] After grading: delete the test data (customers "Test Customer 8595" / "No Email 8595", user `lock.test8595`) from Firestore.
