-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select
    b.id as booking_id,
    c.full_name as customers,
    m.title as movies,
    b.total_amount as bookings,

form bookings b
join customers c on b.customer_id = c.id
join showtimes s on b.showtime_id = s.id
join movies m on s.movie_id = m.id
where c.membership = 'GOLD' and b.status = 'CONFIRMED'
order by b.total_amount desc, b.id asc
;

