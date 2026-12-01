-- F2. Số phim và số vé theo thể loại (xem đề).
select m.genre, count(distinct m.id) as so_phim, coalesce(sum(b.quantity), 0) as so_ve
from movies m
left join showtimes s on s.movie_id = m.id
left join bookings b on b.showtime_id = s.id and b.status = 'CONFIRMED'
group by m.genre
order by so_ve desc, m.genre asc;
