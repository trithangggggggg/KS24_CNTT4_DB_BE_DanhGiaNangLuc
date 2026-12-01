-- F3. Khách mua nhiều vé (xem đề).
select c.full_name as customers, count(b.id) as total_bookings, sum(b.total_amount) as total_spent
from bookings b
join customers c on b.customer_id = c.id
where b.status = 'CONFIRMED'
group by c.id, c.full_name
having count(b.id) > 5
order by total_spent desc, c.full_name asc
;