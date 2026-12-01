-- F3. Khách mua nhiều vé (xem đề).
select c.full_name, c.email, sum(b.quantity) as tong_ve
from bookings b
join customers c on c.id = b.customer_id
where b.status = 'CONFIRMED'
group by c.id, c.full_name, c.email
having sum(b.quantity) >= 6
order by tong_ve desc, c.email asc;
