create table accounts (
  id uuid primary key,
  owner varchar(120) not null,
  balance bigint not null default 0,
  allow_negative boolean not null default false,
  check (allow_negative or balance >= 0)
);

create table transactions (
  id uuid primary key,
  idempotency_key varchar(80) not null unique,
  request_hash varchar(64) not null,
  created_at timestamptz not null default now()
);

create table entries (
  id bigint generated always as identity primary key,
  transaction_id uuid not null references transactions(id),
  account_id uuid not null references accounts(id),
  amount bigint not null check (amount <> 0)
);

create index on entries (account_id, id);