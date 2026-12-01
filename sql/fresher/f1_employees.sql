-- F1. Lệnh CREATE TABLE employees (xem đề). Chỉ tạo bảng employees, không sửa bảng có sẵn.
create table employees (
    id bigint primary key auto_increment,
    full_name varchar(100) not null,
    email varchar(150) not null unique,
    role varchar(20) not null check (role in ('CASHIER', 'MANAGER', 'TECHNICIAN')),
    room_id bigint,
    salary bigint not null check (salary >= 4000000),
    hired_at date not null default current_date,
    constraint fk_employees_room foreign key (room_id) references rooms (id)
);
