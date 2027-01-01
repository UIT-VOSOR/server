-- Bên soạn phải công bố form thì đối tác mới xem và điền được; công bố rồi thì không sửa được nữa (quyết định D-26).
alter table review_forms add column published_at timestamptz;

-- Form đã có đánh giá thì chắc chắn đã được đối tác xem
update review_forms f set published_at = s.submitted_at
from review_submissions s where s.review_form_id = f.id;
