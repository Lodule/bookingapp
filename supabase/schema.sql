-- Booking app schema (version 1: salons and barbers, Akright City)
-- Run this once in the Supabase SQL editor, in a new project.

create extension if not exists btree_gist;

-- Table permissions. Row Level Security (below) still decides which rows each user sees.
-- Without these grants, signed-in users get "permission denied for table users".
grant usage on schema public to anon, authenticated;
grant select, insert, update, delete on all tables in schema public to authenticated;
grant select on all tables in schema public to anon;
alter default privileges in schema public grant select, insert, update, delete on tables to authenticated;
alter default privileges in schema public grant select on tables to anon;

-- ---------------------------------------------------------------------------
-- Users: one row per auth user. Role decides which app screens they see.
-- ---------------------------------------------------------------------------
create table public.users (
  id         uuid primary key references auth.users(id) on delete cascade,
  role       text not null default 'customer' check (role in ('customer', 'provider', 'admin')),
  full_name  text,
  phone      text,
  created_at timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- Providers: a shop or barber. Stays hidden until an admin approves it.
-- ---------------------------------------------------------------------------
create table public.providers (
  id          uuid primary key references public.users(id) on delete cascade,
  shop_name   text not null,
  phone       text not null,
  area        text not null default 'Akright City',
  landmark    text,
  description text,
  photo_urls  text[] not null default '{}',
  category    text not null default 'salon' check (category in ('salon', 'barber')),
  status      text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  created_at  timestamptz not null default now()
);

create table public.services (
  id               uuid primary key default gen_random_uuid(),
  provider_id      uuid not null references public.providers(id) on delete cascade,
  name             text not null,
  price_ugx        integer not null check (price_ugx >= 0),
  duration_minutes integer not null check (duration_minutes between 5 and 480),
  active           boolean not null default true
);

-- Opening hours per weekday (0 = Sunday ... 6 = Saturday), in Kampala local time.
create table public.working_hours (
  id          uuid primary key default gen_random_uuid(),
  provider_id uuid not null references public.providers(id) on delete cascade,
  weekday     integer not null check (weekday between 0 and 6),
  opens_at    time not null,
  closes_at   time not null,
  unique (provider_id, weekday),
  check (closes_at > opens_at)
);

-- ---------------------------------------------------------------------------
-- Bookings
-- ---------------------------------------------------------------------------
create table public.bookings (
  id          uuid primary key default gen_random_uuid(),
  customer_id uuid not null references public.users(id) on delete cascade,
  provider_id uuid not null references public.providers(id) on delete cascade,
  service_id  uuid not null references public.services(id),
  starts_at   timestamptz not null,
  ends_at     timestamptz not null,
  status      text not null default 'pending'
              check (status in ('pending', 'confirmed', 'completed', 'cancelled', 'no_show')),
  -- Generated range used by the exclusion constraint below.
  time_range  tstzrange generated always as (tstzrange(starts_at, ends_at, '[)')) stored,
  created_at  timestamptz not null default now(),
  check (ends_at > starts_at)
);

-- The database refuses overlapping live bookings for the same provider, even when two
-- customers tap "Book" at the same moment. Cancelled and no-show bookings are ignored,
-- so the slot becomes free again.
alter table public.bookings
  add constraint bookings_no_overlap
  exclude using gist (
    provider_id with =,
    time_range with &&
  )
  where (status in ('pending', 'confirmed', 'completed'));

create index bookings_customer_idx on public.bookings (customer_id, starts_at);
create index bookings_provider_idx on public.bookings (provider_id, starts_at);

-- ---------------------------------------------------------------------------
-- Reviews: only allowed for a completed booking that belongs to the reviewer.
-- ---------------------------------------------------------------------------
create table public.reviews (
  id          uuid primary key default gen_random_uuid(),
  booking_id  uuid not null unique references public.bookings(id) on delete cascade,
  customer_id uuid not null references public.users(id) on delete cascade,
  provider_id uuid not null references public.providers(id) on delete cascade,
  rating      integer not null check (rating between 1 and 5),
  comment     text,
  created_at  timestamptz not null default now()
);

create or replace function public.check_review_allowed()
returns trigger language plpgsql as $$
begin
  if not exists (
    select 1 from public.bookings b
    where b.id = new.booking_id
      and b.status = 'completed'
      and b.customer_id = new.customer_id
      and b.provider_id = new.provider_id
  ) then
    raise exception 'Reviews are only allowed for your completed bookings';
  end if;
  return new;
end $$;

create trigger reviews_check
  before insert or update on public.reviews
  for each row execute function public.check_review_allowed();

-- ---------------------------------------------------------------------------
-- Helper functions for Row Level Security
-- ---------------------------------------------------------------------------
create or replace function public.is_admin()
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.users where id = auth.uid() and role = 'admin');
$$;

-- Taken time slots for one shop, visible to everyone. Customers can't read other people's
-- bookings under RLS, so this returns only the start and end times, never who booked.
create or replace function public.booked_ranges(p_provider uuid, p_from timestamptz, p_to timestamptz)
returns table (starts_at timestamptz, ends_at timestamptz)
language sql stable security definer set search_path = public as $$
  select b.starts_at, b.ends_at
  from public.bookings b
  where b.provider_id = p_provider
    and b.status in ('pending', 'confirmed', 'completed')
    and b.starts_at < p_to
    and b.ends_at > p_from;
$$;

-- Analytics for the admin screen. Admins only: anyone else gets an error.
create or replace function public.admin_stats()
returns json
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_admin() then
    raise exception 'Admins only';
  end if;

  return json_build_object(
    'customers', (select count(*) from public.users where role = 'customer'),
    'providers_pending', (select count(*) from public.providers where status = 'pending'),
    'providers_approved', (select count(*) from public.providers where status = 'approved'),
    'bookings_total', (select count(*) from public.bookings),
    'bookings_by_status', (
      select coalesce(json_object_agg(s.status, s.n), '{}'::json)
      from (select status, count(*) as n from public.bookings group by status) s
    ),
    'bookings_last_7_days', (
      select coalesce(json_agg(json_build_object('day', d.day, 'count', d.n) order by d.day), '[]'::json)
      from (
        select to_char(date_trunc('day', b.starts_at at time zone 'Africa/Kampala'), 'YYYY-MM-DD') as day,
               count(*) as n
        from public.bookings b
        where b.starts_at >= now() - interval '7 days'
        group by 1
      ) d
    ),
    'reviews', (select count(*) from public.reviews),
    'avg_rating', (select round(avg(rating)::numeric, 2) from public.reviews)
  );
end $$;

-- Create a users row automatically when someone signs up.
-- Only 'customer' or 'provider' can be chosen at signup. Admins are set manually in SQL.
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  insert into public.users (id, role, full_name)
  values (
    new.id,
    case when new.raw_user_meta_data ->> 'role' = 'provider' then 'provider' else 'customer' end,
    new.raw_user_meta_data ->> 'full_name'
  );
  return new;
end $$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------------
alter table public.users         enable row level security;
alter table public.providers     enable row level security;
alter table public.services      enable row level security;
alter table public.working_hours enable row level security;
alter table public.bookings      enable row level security;
alter table public.reviews       enable row level security;

-- users: you see and edit only your own row (admins see all)
create policy users_select on public.users for select
  using (id = auth.uid() or public.is_admin());
create policy users_update_own on public.users for update
  using (id = auth.uid()) with check (id = auth.uid() and role = (select role from public.users where id = auth.uid()));

-- providers: everyone sees approved shops; owners see and edit their own; admins manage all
create policy providers_select on public.providers for select
  using (status = 'approved' or id = auth.uid() or public.is_admin());
create policy providers_insert_own on public.providers for insert
  with check (id = auth.uid() and status = 'pending');
create policy providers_update_own on public.providers for update
  using (id = auth.uid() or public.is_admin())
  with check (id = auth.uid() or public.is_admin());

-- Owners can edit their shop profile, but only admins can change approval status.
create or replace function public.guard_provider_status()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.status is distinct from old.status and not public.is_admin() then
    raise exception 'Only an admin can change a provider''s approval status';
  end if;
  return new;
end $$;

create trigger providers_guard_status
  before update on public.providers
  for each row execute function public.guard_provider_status();

-- services and working hours: visible when the shop is approved; editable by the owner
create policy services_select on public.services for select
  using (exists (select 1 from public.providers p where p.id = provider_id
                 and (p.status = 'approved' or p.id = auth.uid())));
create policy services_write_owner on public.services for all
  using (provider_id = auth.uid()) with check (provider_id = auth.uid());

create policy hours_select on public.working_hours for select
  using (exists (select 1 from public.providers p where p.id = provider_id
                 and (p.status = 'approved' or p.id = auth.uid())));
create policy hours_write_owner on public.working_hours for all
  using (provider_id = auth.uid()) with check (provider_id = auth.uid());

-- bookings: customers see their own, providers see bookings made with them
create policy bookings_select on public.bookings for select
  using (customer_id = auth.uid() or provider_id = auth.uid() or public.is_admin());

create policy bookings_insert_customer on public.bookings for insert
  with check (
    customer_id = auth.uid()
    and status = 'pending'
    and exists (select 1 from public.providers p where p.id = provider_id and p.status = 'approved')
  );

-- customers may only cancel their own bookings; providers move bookings through their statuses
create policy bookings_update_customer on public.bookings for update
  using (customer_id = auth.uid())
  with check (customer_id = auth.uid() and status = 'cancelled');

create policy bookings_update_provider on public.bookings for update
  using (provider_id = auth.uid())
  with check (provider_id = auth.uid() and status in ('pending', 'confirmed', 'completed', 'cancelled', 'no_show'));

-- reviews: anyone can read; only the customer of a completed booking can write
create policy reviews_select on public.reviews for select using (true);
create policy reviews_insert_customer on public.reviews for insert
  with check (customer_id = auth.uid());

-- ---------------------------------------------------------------------------
-- Admin approval: run this in the SQL editor to approve a provider
-- (replace the id with the provider's user id):
--   update public.providers set status = 'approved' where id = '<provider-id>';
-- To make yourself an admin:
--   update public.users set role = 'admin' where id = '<your-user-id>';
-- ---------------------------------------------------------------------------

-- Re-apply table grants now that every table exists (safe to run again).
grant select, insert, update, delete on all tables in schema public to authenticated;
grant select on all tables in schema public to anon;

-- ---------------------------------------------------------------------------
-- Account deletion (required by Google Play for apps with accounts).
-- Deleting the auth user cascades to public.users, providers, services, hours,
-- bookings, and reviews.
-- ---------------------------------------------------------------------------
create or replace function public.delete_my_account()
returns void
language plpgsql security definer set search_path = public, auth as $$
begin
  if auth.uid() is null then
    raise exception 'Not signed in';
  end if;
  delete from auth.users where id = auth.uid();
end $$;

revoke execute on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

-- ---------------------------------------------------------------------------
-- Review reports and moderation
-- ---------------------------------------------------------------------------
create table if not exists public.review_reports (
  id          uuid primary key default gen_random_uuid(),
  review_id   uuid not null references public.reviews(id) on delete cascade,
  reporter_id uuid not null references public.users(id) on delete cascade,
  reason      text,
  created_at  timestamptz not null default now(),
  unique (review_id, reporter_id)
);

alter table public.review_reports enable row level security;

-- Any signed-in user can report a review, as themselves. Only admins read reports.
create policy review_reports_insert_own on public.review_reports for insert
  with check (reporter_id = auth.uid());
create policy review_reports_select_admin on public.review_reports for select
  using (public.is_admin());
create policy review_reports_delete_admin on public.review_reports for delete
  using (public.is_admin());

-- Admins can remove reviews that break the rules.
create policy reviews_delete_admin on public.reviews for delete
  using (public.is_admin());

grant select, insert, delete on public.review_reports to authenticated;
