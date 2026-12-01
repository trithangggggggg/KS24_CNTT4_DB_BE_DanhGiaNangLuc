-- I2. Suất chiếu buổi tối còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select m.title, r.name as room_name, s.start_time, s.available_seats
from showtimes s
join movies m on m.id = s.movie_id
join rooms r on r.id = s.room_id
where extract(hour from s.start_time) >= 18 and s.available_seats > 0
order by s.start_time asc, room_name asc;
