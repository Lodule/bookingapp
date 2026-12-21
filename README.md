# Akright Booking (version 1)

Android app for booking salons and barbers in Akright City. Built with Kotlin, Jetpack Compose, and Supabase.

Customers browse shops, pick a free slot, and request a booking. Shops confirm or decline, mark visits as completed or no-show, and customers leave reviews after completed visits. Customers pay the shop in person.

## 1. Set up Supabase

1. Create a project at supabase.com (free tier).
2. Open **SQL Editor**, paste the contents of `supabase/schema.sql`, and run it.
3. In **Project Settings > API**, copy the **Project URL** and the **anon public** key.
4. Put them in `local.properties`:

   ```
   supabase.url=https://YOUR-PROJECT.supabase.co
   supabase.anonKey=YOUR-ANON-KEY
   ```

5. In **Authentication > Providers > Email**, turn off "Confirm email" while you test. Turn it back on before launch.

## 2. Make yourself an admin

After you sign up in the app, run this in the SQL Editor (use your user id from **Authentication > Users**):

```sql
update public.users set role = 'admin' where id = '<your-user-id>';
```

Approve a shop after you have visited it:

```sql
update public.providers set status = 'approved' where id = '<provider-user-id>';
```

## 3. Build and run

Open the project folder in Android Studio (Ladybug or newer), let Gradle sync, then run the `app` configuration on a device or emulator (Android 8.0 or newer).

From a terminal:

```powershell
.\gradlew.bat assembleDebug
```

## Project layout

| Path | What it is |
| --- | --- |
| `supabase/schema.sql` | Tables, the no-overlap booking rule, reviews rule, Row Level Security |
| `app/src/main/java/com/bookingapp/akright/data/` | Supabase client, models, repository, slot calculation |
| `app/src/main/java/com/bookingapp/akright/` | Screens: sign-in, customer flow, provider flow |

## Known gaps in version 1

- One booking per shop at a time. Shops with several barbers are not yet supported.
- Providers cannot see the customer's name or phone number yet. Add a database function that exposes only what the shop needs.
- Reminders and confirmation notifications (Firebase Cloud Messaging) are not built yet.
- Sign-in uses email and password. The plan's email one-time code can replace it later.
- No admin screen. Admins use the Supabase dashboard and the SQL above.
