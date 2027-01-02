-- Keep destination preferences separate from feed ownership and reading receipts.
alter table entries add column reader_destinations json null;
alter table catalogue add column default_destinations json null;
