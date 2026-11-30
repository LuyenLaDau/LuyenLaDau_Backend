-- Trial entitlement is stored on the business record itself.  A reserved row
-- consumes the guest's single feature allowance before any AI request is sent.
alter table cv_evaluations
    add column if not exists owner_guest_id uuid,
    add column if not exists trial_status varchar(16) not null default 'SUCCEEDED',
    add column if not exists trial_input_hash varchar(64),
    add column if not exists trial_updated_at timestamptz not null default now();

alter table interview_sessions
    add column if not exists owner_guest_id uuid,
    add column if not exists trial_status varchar(16) not null default 'SUCCEEDED',
    add column if not exists trial_input_hash varchar(64),
    add column if not exists trial_updated_at timestamptz not null default now();

-- Local Hibernate ddl-auto=update may already have added some columns before
-- failing on NOT NULL columns in populated tables. Support that partial state
-- and manual local application before Flyway is enabled.
do $$
begin
    if not exists (select 1 from pg_constraint where conrelid = 'cv_evaluations'::regclass and conname = 'ck_cv_trial_status') then
        alter table cv_evaluations add constraint ck_cv_trial_status
            check (trial_status in ('RESERVED', 'DISPATCHED', 'SUCCEEDED', 'FAILED', 'UNKNOWN'));
    end if;
    if not exists (select 1 from pg_constraint where conrelid = 'cv_evaluations'::regclass and conname = 'ck_cv_single_owner') then
        alter table cv_evaluations add constraint ck_cv_single_owner
            check (not (owner_user_id is not null and owner_guest_id is not null));
    end if;
    if not exists (select 1 from pg_constraint where conrelid = 'interview_sessions'::regclass and conname = 'ck_interview_trial_status') then
        alter table interview_sessions add constraint ck_interview_trial_status
            check (trial_status in ('RESERVED', 'DISPATCHED', 'SUCCEEDED', 'FAILED', 'UNKNOWN'));
    end if;
    if not exists (select 1 from pg_constraint where conrelid = 'interview_sessions'::regclass and conname = 'ck_interview_single_owner') then
        alter table interview_sessions add constraint ck_interview_single_owner
            check (not (owner_user_id is not null and owner_guest_id is not null));
    end if;
end $$;

create unique index if not exists ux_cv_evaluations_single_guest_trial
    on cv_evaluations(owner_guest_id) where owner_guest_id is not null;
create unique index if not exists ux_interview_sessions_single_guest_trial
    on interview_sessions(owner_guest_id) where owner_guest_id is not null;
create index if not exists ix_cv_evaluations_guest on cv_evaluations(owner_guest_id) where owner_guest_id is not null;
create index if not exists ix_interview_sessions_guest on interview_sessions(owner_guest_id) where owner_guest_id is not null;
