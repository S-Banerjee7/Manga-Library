-- Existing positions, jobs, and activity retain their original meaning.
alter table entries add column reading_start varchar(100) null,
  add column start_edition varchar(255) null;
alter table history add column credit_from decimal(32,12) null,
  add column credit_to decimal(32,12) null,
  add column activity_basis varchar(20) null,
  add column credit_labels json null,
  add column active_gain decimal(32,12) null;
alter table jobs add column credit_today boolean not null default false;
alter table accounts add column show_reversals boolean null;
create table history_defaults (
  id tinyint primary key,
  show_reversals boolean not null default false
);
insert into history_defaults(id) values(1);
