-- Sample data from docs/DATA_MODEL.md. Safe to run more than once: nothing is inserted twice.

INSERT INTO categories (name) VALUES
    ('Romance'), ('Mystery'), ('Science Fiction'), ('Fantasy'), ('Historical'), ('Biography'),
    ('Self-help'), ('Memoir'), ('Travel'), ('Cooking'), ('Children''s'), ('Young Adult'),
    ('Comics & Graphic Novels'), ('Poetry'), ('Drama'), ('Science'), ('Philosophy'), ('Religion'),
    ('Language Learning'), ('Fiction'), ('Non-fiction'), ('Thriller'), ('Horror')
ON CONFLICT (name) DO NOTHING;

INSERT INTO brands (name) VALUES
    ('ABC Publishers'), ('Northlight Books'), ('Riverbend Press')
ON CONFLICT (name) DO NOTHING;

INSERT INTO books (isbn, title, author, description, brand_id, language, format, price, stock,
                   copies_sold, delivery_days, launch_date)
SELECT v.isbn, v.title, v.author, v.description, b.id, 'English', v.format, v.price, v.stock,
       v.copies_sold, 3, v.launch_date
FROM (VALUES
    ('9780000000001', 'The Art of Focus', 'Arjun Patel',
     'Practical guide to mastering focus & boosting productivity every day.',
     'ABC Publishers', 'PAPERBACK', 399.00, 25, 120, DATE '2025-02-10'),
    ('9780000000002', 'The Art of Learning', 'Raj Patel',
     'Master the mindset and methods for effective lifelong learning.',
     'ABC Publishers', 'PAPERBACK', 259.00, 30, 95, DATE '2025-03-15'),
    ('9780000000003', 'The Path to Success', 'James Wright',
     'A practical guide to achieving goals with clarity and confidence.',
     'Northlight Books', 'PAPERBACK', 359.00, 20, 110, DATE '2025-04-20'),
    ('9780000000004', 'The Midnight Hour', 'James Adams',
     'Haunting tale of a man''s journey & the shadows of a forgotten past.',
     'Northlight Books', 'PAPERBACK', 299.00, 15, 320, DATE '2025-01-12'),
    ('9780000000005', 'Beneath the Stars', 'Jessica Martin',
     'A heartwarming tale, where two souls discover who you need.',
     'Riverbend Press', 'HARDCOVER', 499.00, 12, 290, DATE '2025-05-08'),
    ('9780000000006', 'The Final Frontier', 'Laura Mitchell',
     'A mission to space secrets to change humanity forever.',
     'Riverbend Press', 'PAPERBACK', 359.00, 18, 260, DATE '2025-06-18'),
    ('9780000000007', 'Joy of Minimalism', 'Daniel Reed',
     'Declutter your life to uncover peace, clarity, and joy.',
     'ABC Publishers', 'PAPERBACK', 149.00, 40, 145, DATE '2026-11-05'),
    ('9780000000008', 'The Vanishing House', 'Clara Nelson',
     'A chilling mystery unfolds within a house that disappears.',
     'Northlight Books', 'EBOOK', 99.00, 50, 40, DATE '2026-11-20'),
    ('9780000000009', 'The Lost Kitten', 'Emily Parker',
     'A heartwarming tale of courage, friendship, and feline adventure.',
     'Riverbend Press', 'HARDCOVER', 339.00, 3, 35, DATE '2026-12-01')
) AS v(isbn, title, author, description, brand, format, price, stock, copies_sold, launch_date)
JOIN brands b ON b.name = v.brand
ON CONFLICT (isbn) DO NOTHING;

INSERT INTO book_categories (book_id, category_id)
SELECT b.id, c.id
FROM (VALUES
    ('9780000000001', 'Non-fiction'), ('9780000000001', 'Self-help'),
    ('9780000000002', 'Non-fiction'), ('9780000000002', 'Self-help'),
    ('9780000000003', 'Non-fiction'), ('9780000000003', 'Self-help'),
    ('9780000000004', 'Fiction'), ('9780000000004', 'Thriller'), ('9780000000004', 'Horror'),
    ('9780000000005', 'Fiction'), ('9780000000005', 'Romance'), ('9780000000005', 'Drama'),
    ('9780000000006', 'Fiction'), ('9780000000006', 'Thriller'),
    ('9780000000007', 'Non-fiction'), ('9780000000007', 'Self-help'),
    ('9780000000008', 'Fiction'), ('9780000000008', 'Horror'),
    ('9780000000009', 'Fiction'), ('9780000000009', 'Children''s')
) AS v(isbn, category)
JOIN books b ON b.isbn = v.isbn
JOIN categories c ON c.name = v.category
ON CONFLICT DO NOTHING;

INSERT INTO coupons (code, discount_amount, expires_at, active)
VALUES ('BOOK100', 100.00, TIMESTAMPTZ '2027-12-31 23:59:59+05:30', true)
ON CONFLICT (code) DO NOTHING;
