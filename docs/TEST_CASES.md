# API test cases

Generated with an ICA agent from `docs/openapi.yaml`, and reviewed against the project rules.
B1, Customer A and similar names are test data, not real records. Paths are relative to `/api`.

| ID | Endpoint | Starting state | Request | Expected status | Expected result |
|---|---|---|---|---|---|
| TC-01 | POST /auth/register | Email `Asha@Example.com` not registered | Valid body with all 4 required fields | 201 | Role `CUSTOMER`, `giftPoints` 100, email stored in lower case |
| TC-02 | POST /auth/register | TC-01 account exists | Same email again | 409 | Code `EMAIL_ALREADY_REGISTERED` |
| TC-03 | POST /auth/register | Guest | Valid body plus extra field `"role":"ADMIN"` | 400 | Rejected, no account created |
| TC-04 | POST /auth/login | Customer A exists | Correct email, wrong password | 401 | Code `INVALID_CREDENTIALS` |
| TC-05 | POST /auth/login | Customer A exists | Correct email and password | 200 | `accessToken`, `tokenType` Bearer, `expiresIn` 3600, user in body |
| TC-06 | POST /auth/logout | Customer A signed in | Valid token, no body | 204 | Token is revoked |
| TC-07 | GET /cart | Token from TC-06 | Reuse the logged-out token | 401 | Code `UNAUTHORIZED` |
| TC-08 | GET /books | Guest; one active and one hidden book match `q` | `?q=<text>` with no token | 200 | Only the active book is returned |
| TC-09 | GET /books | Guest | `?minPrice=500&maxPrice=100` | 400 | Validation error |
| TC-10 | GET /books/{id} | Book B-hidden has `active=false` | Guest request for that id | 404 | Hidden book is not revealed |
| TC-11 | POST /books | Customer A signed in | Valid `BookInput` | 403 | Code `FORBIDDEN` |
| TC-12 | POST /books | Admin signed in; ISBN already used | Valid body with the existing ISBN | 409 | Code `ISBN_ALREADY_EXISTS` |
| TC-13 | POST /books | Admin signed in | Valid body, `brandId` does not exist | 400 | Validation error, no book created |
| TC-14 | GET /cart | Guest | No token | 401 | Code `UNAUTHORIZED` |
| TC-15 | POST /cart/items | Customer A, empty cart; Book B1 stock ≥ 2 | `{bookId:B1, quantity:2}` | 201 | New line, `lineTotal` = price × 2 |
| TC-16 | POST /cart/items | Cart has B1 × 2 | `{bookId:B1, quantity:1}` | 200 | Same line, quantity 3, still one line for B1 |
| TC-17 | POST /cart/items | B1 stock = 5, cart has B1 × 3 | `{bookId:B1, quantity:3}` | 409 | Code `INSUFFICIENT_STOCK`, cart unchanged |
| TC-18 | POST /cart/items | Customer A signed in | `{bookId:B1, quantity:0}` | 400 | `quantity` must be 1 or more |
| TC-19 | PUT /cart/items/{id} | The cart line belongs to Customer B | Customer A sends `{quantity:1}` | 404 | Does not reveal the line exists, B's line unchanged |
| TC-20 | POST /addresses | Customer A signed in | Valid `AddressInput`, `pinCode` "560001" | 201 | Address saved with an `id`, all fields echoed |
| TC-21 | POST /checkout/quote | Customer A, cart B1 × 2 (price 100.00), valid coupon `VALIDCODE` worth D | `{couponCode:"validcode"}` (lower case) | 200 | `couponCode` "VALIDCODE", subtotal 200.00, tax 24.00, delivery 0.00, discount D, total 224.00 − D. Nothing is changed. |
| TC-22 | POST /checkout/quote | Same cart, coupon `EXPIREDCODE` is expired | `{couponCode:"EXPIREDCODE"}` | 400 | Code `INVALID_COUPON` |
| TC-23 | POST /checkout/quote | Same cart, no coupon `NOSUCHCODE` exists | `{couponCode:"NOSUCHCODE"}` | 400 | Code `INVALID_COUPON` |
| TC-24 | POST /checkout/quote | Same cart, Customer A has 100 gift points | `{pointsToUse:101}` | 400 | Code `INSUFFICIENT_GIFT_POINTS` |
| TC-25 | POST /orders | Same cart, address A1 belongs to Customer A, 100 points | `{addressId:A1, couponCode:"VALIDCODE", pointsToUse:50}` | 201 | `PENDING_PAYMENT`, discount D, `pointsUsed` 50, total 174.00 − D. Stock, points and cart are unchanged. |
| TC-26 | POST /orders | Customer A, empty cart, address A1 | `{addressId:A1}` | 409 | Code `CART_EMPTY`, no order created |
| TC-27 | POST /orders | Customer A, cart B1 × 1. Address X belongs to Customer B | `{addressId:X}` | 404 | Does not reveal that address X exists. No order is created and the cart is unchanged. |
| TC-28 | GET /orders/{id} | Order O-B belongs to Customer B | Customer A requests O-B | 404 | Does not reveal that the order exists. Customer B's order is unchanged. |
| TC-29 | POST /orders/{id}/payments | Customer A, the `PENDING_PAYMENT` order from TC-25 (B1 × 2, `pointsUsed` 50). B1 stock S, `copiesSold` C, A has 100 points | `{method:"UPI", token:"tok_success"}` | 201 | `payment.status` SUCCESS, amount = order `total`, order `CONFIRMED` with `confirmedAt` set. B1 stock is S−2, `copiesSold` is C+2, A has 50 points, cart is empty. |
| TC-30 | POST /orders/{id}/payments | Customer A, new `PENDING_PAYMENT` order O2 (B1 × 1, cart filled). Stock, points and `copiesSold` noted | `{method:"CREDIT_CARD", token:"tok_decline"}` | 201 | `payment.status` DECLINED, order stays `PENDING_PAYMENT`, no `confirmedAt`. Stock, points, `copiesSold` and cart are unchanged. |
| TC-31 | POST /orders/{id}/payments | Order O2 after the decline in TC-30 | `{method:"CREDIT_CARD", token:"tok_success"}` | 201 | `payment.status` SUCCESS, order `CONFIRMED`. Stock, points and `copiesSold` change once, and the cart is emptied. |
| TC-32 | POST /orders/{id}/payments | Order O2 is `CONFIRMED` (after TC-31). Stock, points and `copiesSold` noted | `{method:"CREDIT_CARD", token:"tok_success"}` | 409 | Code `ORDER_NOT_PAYABLE`. No second deduction of stock or points, and the order stays `CONFIRMED`. |
| TC-33 | POST /orders/{id}/payments | Customer A, `PENDING_PAYMENT` order O3 (B1 × 2). Afterwards another customer's paid order leaves B1 stock at 1 | `{method:"WALLET", token:"tok_success"}` | 409 | Code `INSUFFICIENT_STOCK`. O3 stays `PENDING_PAYMENT` with no `confirmedAt`. Stock, `copiesSold`, A's points and A's cart are unchanged. |
| TC-34 | POST /orders/{id}/payments | B1 stock 1, `copiesSold` C. Customer A and Customer B each have a `PENDING_PAYMENT` order for B1 × 1 (O-A, O-B). Both have 100 points. | Both send `{method:"UPI", token:"tok_success"}` at the same time | One 201, one 409 | The winner gets `payment.status` SUCCESS and a `CONFIRMED` order. The loser gets `INSUFFICIENT_STOCK`, and its order stays `PENDING_PAYMENT` with no points deducted and its cart unchanged. B1 stock ends at 0 (never negative) and `copiesSold` is C+1. |
| TC-35 | POST /orders/{id}/cancel | Customer A, `CONFIRMED` order O (B1 × 2, `pointsUsed` 50). `confirmedAt` is exactly 48 hours 0 minutes 0 seconds before the request. Noted: B1 stock S, `copiesSold` C, A's points P. | No body | 200 | Order `CANCELLED` with `cancelledAt` set. B1 stock is S+2, `copiesSold` is C−2, A's points are P+50. Payment status is `REFUNDED` with `refundedAt` set. |
| TC-36 | POST /orders/{id}/cancel | Same setup as TC-35, but `confirmedAt` is 48 hours and 1 second before the request. Noted: stock S, `copiesSold` C, points P. | No body | 409 | Code `CANCEL_WINDOW_EXPIRED`. The order stays `CONFIRMED`. Stock S, `copiesSold` C and points P are unchanged. Payment stays `SUCCESS`. |
| TC-37 | POST /orders/{id}/cancel | Customer A, `PENDING_PAYMENT` order O4 (unpaid, or after a `tok_decline`). Noted: stock, `copiesSold`, points. | No body | 409 | Code `ORDER_NOT_CANCELLABLE`. The order stays `PENDING_PAYMENT`. Stock, `copiesSold`, points and cart are unchanged. No refund is made. |
| TC-38 | POST /orders/{id}/cancel | Order O from TC-35, already `CANCELLED`. Noted: stock S+2, `copiesSold` C−2, points P+50. | Second cancel, no body | 409 | Code `ORDER_NOT_CANCELLABLE`. The order stays `CANCELLED`. Stock, `copiesSold` and points do not change a second time. Payment stays `REFUNDED`. |
| TC-39 | POST /orders/{id}/buy-again | Customer A, old order with B1 × 1 and B2 × 1. B2 is hidden by admin (`active=false`). B1 is active with enough stock. Cart is empty. | No body | 200 | `added` has B1 (quantity 1). `skipped` has B2 with reason `BOOK_UNAVAILABLE`. `cart` contains only B1, and no 409 is returned because one book was added. |
| TC-40 | GET /recommendations | Customer A has a `CONFIRMED` order with B1 (category C1). Active books B2 and B3 are also in C1, and B3 has more `copiesSold` than B2. | `?page=1&size=20` with A's token | 200 | B1 is not in `items`. B2 and B3 are returned, with B3 first (`copiesSold` highest first). |

## Notes for running these tests

- **Time control (TC-35, TC-36):** use the injectable clock, or set `confirmedAt` in the test data.
- **Payment status after cancel (TC-35, TC-36, TC-38):** the API does not return it, so check
  `REFUNDED` and `refundedAt` in the database.
- **Stock, points and copies sold:** read them from the API where possible, otherwise from the
  database.
- **TC-34:** only check that exactly one payment succeeds and the other gets 409. Either customer
  can win.
