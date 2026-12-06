-- Schema is owned by Flyway: Hibernate runs with ddl-auto=validate and never creates tables.

create table app_user (
    id            uuid         not null,
    email         varchar(255) not null,
    password_hash varchar(100) not null,
    role          varchar(20)  not null,
    created_at    timestamptz  not null,
    constraint pk_app_user primary key (id),
    constraint uk_app_user_email unique (email)
);

create table refresh_token (
    id         uuid        not null,
    user_id    uuid        not null,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    revoked    boolean     not null default false,
    created_at timestamptz not null,
    constraint pk_refresh_token primary key (id),
    constraint uk_refresh_token_hash unique (token_hash),
    constraint fk_refresh_token_user foreign key (user_id) references app_user (id) on delete cascade
);

create index ix_refresh_token_user on refresh_token (user_id);

create table product (
    id         uuid           not null,
    sku        varchar(40)    not null,
    name       varchar(160)   not null,
    price      numeric(12, 2) not null,
    active     boolean        not null default true,
    created_at timestamptz    not null,
    constraint pk_product primary key (id),
    constraint uk_product_sku unique (sku),
    constraint ck_product_price check (price > 0)
);

create table purchase_order (
    id          uuid           not null,
    customer_id uuid           not null,
    status      varchar(20)    not null,
    total       numeric(12, 2) not null,
    version     bigint         not null default 0,
    created_at  timestamptz    not null,
    updated_at  timestamptz    not null,
    constraint pk_purchase_order primary key (id),
    constraint fk_purchase_order_customer foreign key (customer_id) references app_user (id),
    constraint ck_purchase_order_total check (total >= 0)
);

create index ix_purchase_order_customer on purchase_order (customer_id, created_at desc);

create table order_item (
    id         uuid           not null,
    order_id   uuid           not null,
    product_id uuid           not null,
    quantity   integer        not null,
    unit_price numeric(12, 2) not null,
    constraint pk_order_item primary key (id),
    constraint fk_order_item_order foreign key (order_id) references purchase_order (id) on delete cascade,
    constraint fk_order_item_product foreign key (product_id) references product (id),
    constraint ck_order_item_quantity check (quantity > 0)
);

create index ix_order_item_order on order_item (order_id);
