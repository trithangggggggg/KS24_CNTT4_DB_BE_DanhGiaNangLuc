-- F2. Số phim và số vé theo thể loại (xem đề).
select genre, count(distinct m.id) as movie_count, sum(tickets_sold) as total_tickets_sold
from movies m
join showtimes s on m.id = s.movie_id
group by genre
order by genre asc;
