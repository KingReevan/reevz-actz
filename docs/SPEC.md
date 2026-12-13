# Reevz Actz — spec

The source of truth for screens and behaviour: the owner's brief, verbatim, then the decisions
that settle what it leaves open. Don't add features beyond this; where it's silent, ask.

## The brief (2026-11-28)

> I want you to build an android app. I have the Nothing Phone 2a. This is a very simple app that
> will help me plan my days. When the app first opens, it will have a list of things that I planned
> to do the day before. I should be able to cross out each item when I'm done. There must be a
> bottom navigation bar. This navigation bar will have just 2 buttons. One will be home (where the
> planned things are shown) and one is 'plan'. When I click on this second 'plan' button then I
> will just be taken to a simple interface where I write down the things that have to be done
> 'TOMMORROW'. These will then be shown in the home page the next day. And so the cycle repeats.
> In short, I plan the stuff to do the night before so this will help me. These things are not
> tasks, they are not strict at all, they are just things that I plan to do and I may or may not
> do them. Only the past 7 days can be stored.
>
> The way I enter the 'things to do' must be straightforward. There are at least 4 text boxes that
> are shown in the plan tab's UI. I just type in the activity and that's it. There can be a '+'
> button at the bottom in case I need to add more activities.
>
> After I enter these activities in the plan tab then it must be shown to me in the Home tab the
> next day.
>
> When the app first arrives on my phone, both tabs can be empty (void of activities). I also
> don't need any other fancy features. Keep the app minimal.
>
> Just keep a settings icon on the top right where I can view the activities I did in the past 7
> days and also if there is any other important setting you can put it here.
>
> In the home tab, the activities will be shown to me like a clean list that is read-only.
>
> App Name: Reevz Actz
> App icon: person dancing

## Additions

### Carry over (2026-12-02)

> I want you to add a 'carry over' option in this app. There are some days where I can't really do
> the activity. So I want to carry it over to the next day. In the UI, I will hold an activity and
> then a context menu appears with only one menu-item called 'carry over'. When 'carry over' is
> clicked then that activity will appear in the plan section as an input. As a result, when I wake
> up the next day, it will become an activity for me to complete on this new day.

### Adding on the day (2026-12-07)

> Actually, I want to be able to add tasks on the home page too (todays page). There will be text
> boxes that will appear under the planned tasks. This is helpful when I have to do a task on that
> day itself. Just do this please.

### Cloud backup and sync (2026-12-13)

> Later, I will make a desktop version of this app. Therefore, I want to use Neon DB as a cloud
> backup to sync the activities on phone and desktop.

Then, on how it should work:

> use Neon Auth with the Data API, keep everything in the cloud. Let it sync when changes are made.

Built as D9.

### Desktop app (2026-12-13)

> Now you must make the desktop app for me. Make it in
> "C:\Users\reeva\OneDrive\Desktop\reevz_actz_desktop". Use the most convenient tech stack. Keep in
> mind that I don't mind it being a web app. I just want the shortcut to be available on my
> desktop: "C:\Users\reeva\OneDrive\Desktop" And test the syncing thoroughly

Built as D10.

## Decisions

**D1 — When a day starts (owner's choice).** Settings has "New day starts at", 12 AM–6 AM,
4 AM by default. Until then Home still shows the day that's ending and Plan is still for the day
you'll wake up to, so planning at 12:40 AM fills in that same morning.

**D2 — Past 7 days (owner's choice).** Settings lists each of the seven days before today that had
a plan, newest first: everything planned, the crossed-out ones marked done (red dot), the rest
faded, with "n of m done". Days with no plan aren't listed. Today is Home's, not history's.
Anything older than seven days is deleted.

**D3 — Look (owner's choice).** Nothing style: black and white with one red accent, dot-matrix
headings (Doto). Light or dark follows the phone; there is no theme setting.

**D4 — Home.** Read-only list of today's plan in the order written. Tapping an activity crosses it
out (strikethrough, red dot, haptic tick); tapping again brings it back. Holding one offers
"Carry over" (D7). Under the list, a box adds more for today (D8). Nothing planned → the box,
then a short message and a "Plan tomorrow" button that opens Plan.

**D5 — Plan.** Always for tomorrow, with the date in the header. At least four boxes; + adds one
and puts the cursor in it. Saves as you type — no Save button. Enter moves to the next box. A
box's × empties it, or removes it when there are more than four. Blank boxes aren't saved.
Plan can be reopened and edited all evening; once the new day starts it becomes that day's Home
and Plan starts empty for the next.

**D6 — Storage.** On the phone (Room), and — only once signed in — in the cloud too (D9). No
Android backups (Google Drive, device-to-device), as in the sibling apps: the cloud copy is the
app's own. The phone keeps its seven days (D2); the cloud keeps every day.

**D7 — Carry over.** Holding an activity on Home opens a menu with one item, "Carry over" (the
held row stays lit while it's open). It moves the activity to tomorrow's Plan as an ordinary box —
editable or clearable like the rest — in the first empty box after the ones already written in, or
a new box if they're all full. It **disappears from today** (owner's choice), so it isn't in
today's history either. If tomorrow's plan already has it, it isn't doubled. Done or not, any
activity can be carried over; on the new day it is on Home, not crossed out.

**D8 — Adding on the day.** Under today's list on Home there is one box, "Add something for
today", styled like Plan's. Enter (or the + that shows in it once something is typed) adds it to
the end of today's list — an ordinary activity: crossed out with a tap, carried over with a hold,
kept in the past 7 days — and leaves an empty box with the cursor in it for the next one, so the
boxes keep coming as long as you type (as Enter moves to the next box on Plan). Enter in an empty
box puts the keyboard away. What's typed but not yet added stays in the box while you switch tabs.
Added ones aren't marked differently from planned ones. Tomorrow's plan is untouched.

**D9 — Cloud backup and sync (2026-12-13).** Neon Auth (email and password) with the Neon Data
API, as asked. Settings has a "Cloud backup" section: signed out, "Back up and sync" opens a
sign-in dialog (or "Create an account"); signed in, it shows the email, how syncing is going
("Synced at 10:42", "Syncing…", "Offline…") and Sign out. The app works the same signed out —
nothing leaves the phone until you sign in. Signing in sends everything on the phone up to the
account and brings the account's past week down; signing out keeps what's on the phone.
- *What syncs:* the activities — text, day, order, crossed out, removed (carried over, or a box
  emptied on Plan). Not the "New day starts at" setting, which is per device.
- *When:* a moment after each change here; when the app comes on screen; and every minute while
  it's on screen, to bring in changes made on another device. Changes made offline wait and go
  up later. There is no background sync while the app is closed (it would need a new library).
- *Conflicts (my default; not asked):* the last change to reach the cloud wins, per activity. A
  change on this phone that hasn't gone up yet is kept over the cloud's older one.
- *Plan:* changes from another device to tomorrow's plan appear in Plan's boxes as they arrive.
- *Cloud:* every day is kept (`cloud/schema.sql`); each account sees only its own rows (row-level
  security), and removing an activity marks it removed rather than deleting it. Email verification
  is off and Neon's shared email sender is used, so there is no "forgot password" yet.

**D10 — Desktop app (2026-12-13).** In `C:\Users\reeva\OneDrive\Desktop\reevz_actz_desktop`,
opened from "Reevz Actz" on the desktop. A web app, as allowed: a small Node server on this
computer (Node only, no other libraries) and the page in a window of its own (Chrome's app mode
with a profile of the app's own, or Edge's if there's no Chrome: no tabs or address bar). The same
three screens, look (light or dark follows Windows) and rules as the phone (D1–D9), on the same
account and cloud.
- *A mouse, not a finger:* right-click an activity on Home, or hold the mouse on it, for "Carry
  over"; a click crosses it out (Space and Enter too).
- *Times and dates* follow Windows' settings (its 12/24-hour clock), as the phone follows its own.
- *Storage:* `%LOCALAPPDATA%\ReevzActz` — not OneDrive, as it holds the sign-in session. The past
  seven days, like the phone; the cloud keeps every day.
- *Sync:* as the phone's — a moment after each change, when the window is clicked or shown, and
  every minute while a window is open. The app quits 15 seconds after its last window closes
  (after a last sync), so nothing runs in the background and nothing syncs while it's closed.
