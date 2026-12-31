# Features

Taken from the customer journeys and wireframes in the capstone instructions.

## Included

| # | Feature | Who | Rule |
| --- | --- | --- | --- |
| F1 | Register, sign in, sign out | Everyone | A new customer starts with 100 gift points |
| F2 | Browse categories and brands | Everyone | A brand is the book's publisher |
| F3 | Search, filter and sort books | Everyone | Filter by category, brand, language, format and price range |
| F4 | Book details | Everyone | Shows the price in rupees and an estimated delivery date |
| F5 | Related books | Everyone | Books that share a category, without the book itself |
| F6 | Bestsellers and new launches | Everyone | By copies sold, and by launch date |
| F7 | Recommendations | Customer | From past order categories; bestsellers if there are no orders |
| F8 | Cart | Customer | Add, change quantity, remove |
| F9 | Delivery addresses | Customer | Save, choose, change, delete |
| F10 | Checkout totals | Customer | Subtotal + tax + delivery - discount - gift points, never below zero |
| F11 | Coupon and gift points | Customer | 1 point = 1 rupee |
| F12 | Payment and confirmation | Customer | Credit card, debit card, UPI or wallet; simulated |
| F13 | Order history and Buy Again | Customer | Buy Again adds the available books to the cart |
| F14 | Cancel an order | Customer | Within 48 hours of confirmation; stock and points are returned |
| F15 | Add, change and remove books | Admin | A removed book is hidden, so past orders still work |

## Not included (future work)

Wishlist, reviews and ratings, writer pages, returns, store setup and policies, a real payment
gateway, and cloud deployment. They appear in the screens or the architecture picture, but not in
the numbered customer journeys.

## Assumptions

- Tax is 12 percent and can be changed in the settings. The wireframe does not state a rate.
- Delivery is free, as on the cart screen.
- The cart screen shows a total of 470 rupees and the payment screen shows 580. The server
  calculates one total and both screens show it.
- Guests can browse, but must sign in to use a cart.
- "Bestsellers this Month" uses all copies sold, not only this month's.

### Decisions for the API (see `docs/openapi.yaml`)

Confirmed by the product owner:

- A hidden (removed) book cannot be restored. Delete is one-way, and the update call cannot set `active`.
- Recommendations leave out books the customer has already bought (in a confirmed order). If
  nothing is left, or there are no orders, the bestsellers the customer has not bought are shown.
- A login token lasts 1 hour (`expiresIn` is 3600).
- A password has 8 to 72 characters, and no other rules.
- Each filter takes one value.
- `copiesSold` goes up on a successful payment and down when an order is cancelled.
- Only a confirmed order can be cancelled. An unpaid order gives 409.
- The cart screen has an Apply Coupon box, so checkout and order requests accept `couponCode`.
  There are no admin endpoints for coupons.

Made by the API designer:

- A customer sees only their own data. Another user's record gives 404, not 403.
- Creating an order does not take stock or gift points. A successful payment confirms the order,
  reduces stock, deducts the gift points and removes the paid books from the cart: for each book in the
  order, the ordered quantity is taken off its cart line (the line is deleted when nothing is left). Other
  books in the cart, and copies added after the order was created, stay. Stock and points are checked again at payment.
- A declined payment returns 201 with status `DECLINED`. The order stays unpaid and the customer can try again.
- Cancelling returns the stock and gift points, and marks the payment `REFUNDED`.
- Adding a book that is already in the cart increases the quantity of the existing line.
- Buy Again adds the ordered quantities. It skips hidden books and books where the cart quantity would
  be more than the stock. It gives 409 if nothing could be added.
- The discount is applied before gift points. Tax is calculated on the subtotal, before the discount.
- An unknown, inactive or expired coupon, or more points than the customer has, gives 400.
- Registering returns the new user, not a token. The user then signs in. The role is always CUSTOMER.
- Book search text matches title, author and ISBN. Lists use `page` (from 1) and `size` (default 20, at most 100).
- Related books and recommendations are sorted by copies sold, highest first.
- A hidden book gives 404 on every book endpoint, including for admins.
- Admins can choose only existing brands and categories. There are no endpoints to add them.

