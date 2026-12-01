-- I2. Suất chiếu buổi tối còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select title, room_name, start_time, available_seats
from showtimes
where start_time >= '2026-12-05 18:00:00' and
      start_time <= '2026-23-05 23:59:59'
order by start_time asc, roome_name asc;