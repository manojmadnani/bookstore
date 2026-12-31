# API test cases

Generated with an ICA agent from `docs/openapi.yaml`, and reviewed against the project rules.
B1, Customer A and similar names are test data, not real records. Paths are relative to `/api`.

| ID | Endpoint | Starting state | Request | Expected status | Expected result | Automated test |
|---|---|---|---|---|---|---|
| TC-01 | POST /auth/register | Email `Asha@Example.com` not registered | Valid body with all 4 required fields | 201 | Role `CUSTOMER`, `giftPoints` 100, email stored in lower case | `AuthControllerTest#registerCreatesACustomerWith100GiftPoints` |
| TC-02 | POST /auth/register | TC-01 account exists | Same email again | 409 | Code `EMAIL_ALREADY_REGISTERED` | `AuthControllerTest#duplicateEmailGives409EvenWithOtherLetterCase` |
| TC-03 | POST /auth/register | Guest | Valid body plus extra field `"role":"ADMIN"` | 400 | Rejected, no account created | `AuthControllerTest#nobodyCanRegisterAsAdminOrPickGiftPoints` |
| TC-04 | POST /auth/login | Customer A exists | Correct email, wrong password | 401 | Code `INVALID_CREDENTIALS` | `AuthControllerTest#wrongPasswordAndUnknownEmailBothGive401` |
| TC-05 | POST /auth/login | Customer A exists | Correct email and password | 200 | `accessToken`, `tokenType` Bearer, `expiresIn` 3600, user in body | `AuthControllerTest#loginReturnsASignedTokenThatExpiresInOneHour` |
| TC-06 | POST /auth/logout | Customer A signed in | Valid token, no body | 204 | Token is revoked | `AuthControllerTest#afterLogoutTheTokenDoesNotWorkAnyMore` |
| TC-07 | GET /cart | Token from TC-06 | Reuse the logged-out token | 401 | Code `UNAUTHORIZED` | `TestCaseGapsTest#tc07_aLoggedOutTokenGives401OnTheCart` |
| TC-08 | GET /books | Guest; one active and one hidden book match `q` | `?q=<text>` with no token | 200 | Only the active book is returned | `TestCaseGapsTest#tc08_aGuestSearchReturnsTheActiveBookAndNotTheHiddenOne` |
| TC-09 | GET /books | Guest | `?minPrice=500&maxPrice=100` | 400 | Validation error | `BookReadTest#invalidSearchParametersGive400 (case `minPrice=500&maxPrice=100`)` |
| TC-10 | GET /books/{id} | Book B-hidden has `active=false` | Guest request for that id | 404 | Hidden book is not revealed | `TestCaseGapsTest#tc10_aHiddenBookIsNotRevealedToAGuest` |
| TC-11 | POST /books | Customer A signed in | Valid `BookInput` | 403 | Code `FORBIDDEN` | `BookAdminTest#aCustomerCannotAddAChangeOrRemoveABook` |
| TC-12 | POST /books | Admin signed in; ISBN already used | Valid body with the existing ISBN | 409 | Code `ISBN_ALREADY_EXISTS` | `BookAdminTest#duplicateIsbnGives409` |
| TC-13 | POST /books | Admin signed in | Valid body, `brandId` does not exist | 400 | Validation error, no book created | `BookAdminTest#unknownBrandOrCategoryGives400` |
| TC-14 | GET /cart | Guest | No token | 401 | Code `UNAUTHORIZED` | `TestCaseGapsTest#tc14_aGuestCannotReadTheCart` |
| TC-15 | POST /cart/items | Customer A, empty cart; Book B1 stock ≥ 2 | `{bookId:B1, quantity:2}` | 201 | New line, `lineTotal` = price × 2 | `TestCaseGapsTest#tc15_addingABookToAnEmptyCartCreatesALineWithPriceTimesQuantity` |
| TC-16 | POST /cart/items | Cart has B1 × 2 | `{bookId:B1, quantity:1}` | 200 | Same line, quantity 3, still one line for B1 | `CartAddressTest#addingABookTwiceKeepsOneLineAndAddsTheQuantity` |
| TC-17 | POST /cart/items | B1 stock = 5, cart has B1 × 3 | `{bookId:B1, quantity:3}` | 409 | Code `INSUFFICIENT_STOCK`, cart unchanged | `TestCaseGapsTest#tc17_addingMoreThanTheStockGives409AndTheCartIsUnchanged` |
| TC-18 | POST /cart/items | Customer A signed in | `{bookId:B1, quantity:0}` | 400 | `quantity` must be 1 or more | `TestCaseGapsTest#tc18_aQuantityOfZeroGives400AndNamesTheQuantityField` |
| TC-19 | PUT /cart/items/{id} | The cart line belongs to Customer B | Customer A sends `{quantity:1}` | 404 | Does not reveal the line exists, B's line unchanged | `CartAddressTest#aCustomerCannotSeeOrChangeAnotherCustomersCart` |
| TC-20 | POST /addresses | Customer A signed in | Valid `AddressInput`, `pinCode` "560001" | 201 | Address saved with an `id`, all fields echoed | `TestCaseGapsTest#tc20_aSavedAddressEchoesEveryFieldAndGetsAnId` |
| TC-21 | POST /checkout/quote | Customer A, cart B1 × 2 (price 100.00), valid coupon `VALIDCODE` worth D | `{couponCode:"validcode"}` (lower case) | 200 | `couponCode` "VALIDCODE", subtotal 200.00, tax 24.00, delivery 0.00, discount D, total 224.00 − D. Nothing is changed. | `TestCaseGapsTest#tc21_aQuoteWithALowerCaseCouponShowsEveryAmountAndChangesNothing` |
| TC-22 | POST /checkout/quote | Same cart, coupon `EXPIREDCODE` is expired | `{couponCode:"EXPIREDCODE"}` | 400 | Code `INVALID_COUPON` | `CheckoutOrderTest#anExpiredCouponIsNotAllowed` |
| TC-23 | POST /checkout/quote | Same cart, no coupon `NOSUCHCODE` exists | `{couponCode:"NOSUCHCODE"}` | 400 | Code `INVALID_COUPON` | `CheckoutOrderTest#anUnknownOrInactiveCouponIsNotAllowed` |
| TC-24 | POST /checkout/quote | Same cart, Customer A has 100 gift points | `{pointsToUse:101}` | 400 | Code `INSUFFICIENT_GIFT_POINTS` | `CheckoutOrderTest#moreGiftPointsThanTheUserHasIsNotAllowed` |
| TC-25 | POST /orders | Same cart, address A1 belongs to Customer A, 100 points | `{addressId:A1, couponCode:"VALIDCODE", pointsToUse:50}` | 201 | `PENDING_PAYMENT`, discount D, `pointsUsed` 50, total 174.00 − D. Stock, points and cart are unchanged. | `TestCaseGapsTest#tc25_anOrderWithACouponAndPointsIsPendingAndChangesNoStockPointsOrCart` |
| TC-26 | POST /orders | Customer A, empty cart, address A1 | `{addressId:A1}` | 409 | Code `CART_EMPTY`, no order created | `CheckoutOrderTest#anEmptyCartIsNotAllowed` |
| TC-27 | POST /orders | Customer A, cart B1 × 1. Address X belongs to Customer B | `{addressId:X}` | 404 | Does not reveal that address X exists. No order is created and the cart is unchanged. | `CheckoutOrderTest#aCustomerCannotOrderToAnotherCustomersAddress` |
| TC-28 | GET /orders/{id} | Order O-B belongs to Customer B | Customer A requests O-B | 404 | Does not reveal that the order exists. Customer B's order is unchanged. | `CheckoutOrderTest#aCustomerCannotReadAnotherCustomersOrder` |
| TC-29 | POST /orders/{id}/payments | Customer A, the `PENDING_PAYMENT` order from TC-25 (B1 × 2, `pointsUsed` 50). B1 stock S, `copiesSold` C, A has 100 points | `{method:"UPI", token:"tok_success"}` | 201 | `payment.status` SUCCESS, amount = order `total`, order `CONFIRMED` with `confirmedAt` set. B1 stock is S−2, `copiesSold` is C+2, A has 50 points, and the paid books are taken out of the cart (the cart is empty here, because it held only B1 × 2). | `PaymentTest#successfulPaymentConfirmsTheOrderAndChangesEverythingOnce` |
| TC-30 | POST /orders/{id}/payments | Customer A, new `PENDING_PAYMENT` order O2 (B1 × 1, cart filled). Stock, points and `copiesSold` noted | `{method:"CREDIT_CARD", token:"tok_decline"}` | 201 | `payment.status` DECLINED, order stays `PENDING_PAYMENT`, no `confirmedAt`. Stock, points, `copiesSold` and cart are unchanged. | `PaymentTest#aDeclinedPaymentKeepsTheOrderPendingAndChangesNothing` |
| TC-31 | POST /orders/{id}/payments | Order O2 after the decline in TC-30 | `{method:"CREDIT_CARD", token:"tok_success"}` | 201 | `payment.status` SUCCESS, order `CONFIRMED`. Stock, points and `copiesSold` change once, and the paid books are taken out of the cart. | `TestCaseGapsTest#tc31_afterADeclineASuccessfulPaymentChangesStockPointsAndCopiesOnceAndEmptiesTheCart` |
| TC-32 | POST /orders/{id}/payments | Order O2 is `CONFIRMED` (after TC-31). Stock, points and `copiesSold` noted | `{method:"CREDIT_CARD", token:"tok_success"}` | 409 | Code `ORDER_NOT_PAYABLE`. No second deduction of stock or points, and the order stays `CONFIRMED`. | `PaymentTest#payingAgainForAConfirmedOrderGives409AndChangesNothing` |
| TC-33 | POST /orders/{id}/payments | Customer A, `PENDING_PAYMENT` order O3 (B1 × 2). Afterwards another customer's paid order leaves B1 stock at 1 | `{method:"WALLET", token:"tok_success"}` | 409 | Code `INSUFFICIENT_STOCK`. O3 stays `PENDING_PAYMENT` with no `confirmedAt`. Stock, `copiesSold`, A's points and A's cart are unchanged. | `PaymentTest#whenStockIsShortPaymentGives409AndNothingChanges` |
| TC-34 | POST /orders/{id}/payments | B1 stock 1, `copiesSold` C. Customer A and Customer B each have a `PENDING_PAYMENT` order for B1 × 1 (O-A, O-B). Both have 100 points. | Both send `{method:"UPI", token:"tok_success"}` at the same time | One 201, one 409 | The winner gets `payment.status` SUCCESS and a `CONFIRMED` order. The loser gets `INSUFFICIENT_STOCK`, and its order stays `PENDING_PAYMENT` with no points deducted and its cart unchanged. B1 stock ends at 0 (never negative) and `copiesSold` is C+1. | `PaymentConcurrencyTest#twoPaymentsForTheLastCopyOnlyOneSucceedsAndStockIsZero` |
| TC-35 | POST /orders/{id}/cancel | Customer A, `CONFIRMED` order O (B1 × 2, `pointsUsed` 50). `confirmedAt` is exactly 48 hours 0 minutes 0 seconds before the request. Noted: B1 stock S, `copiesSold` C, A's points P. | No body | 200 | Order `CANCELLED` with `cancelledAt` set. B1 stock is S+2, `copiesSold` is C−2, A's points are P+50. Payment status is `REFUNDED` with `refundedAt` set. | `CancelTest#exactly48HoursAfterConfirmationIsStillWithinTheLimit` |
| TC-36 | POST /orders/{id}/cancel | Same setup as TC-35, but `confirmedAt` is 48 hours and 1 second before the request. Noted: stock S, `copiesSold` C, points P. | No body | 409 | Code `CANCEL_WINDOW_EXPIRED`. The order stays `CONFIRMED`. Stock S, `copiesSold` C and points P are unchanged. Payment stays `SUCCESS`. | `CancelTest#justAfter48HoursCancelGives409AndNothingChanges` |
| TC-37 | POST /orders/{id}/cancel | Customer A, `PENDING_PAYMENT` order O4 (unpaid, or after a `tok_decline`). Noted: stock, `copiesSold`, points. | No body | 409 | Code `ORDER_NOT_CANCELLABLE`. The order stays `PENDING_PAYMENT`. Stock, `copiesSold`, points and cart are unchanged. No refund is made. | `CancelTest#anOrderThatIsStillPendingCannotBeCancelled` |
| TC-38 | POST /orders/{id}/cancel | Order O from TC-35, already `CANCELLED`. Noted: stock S+2, `copiesSold` C−2, points P+50. | Second cancel, no body | 409 | Code `ORDER_NOT_CANCELLABLE`. The order stays `CANCELLED`. Stock, `copiesSold` and points do not change a second time. Payment stays `REFUNDED`. | `CancelTest#cancellingASecondTimeGives409AndDoesNotGiveBackAnythingTwice` |
| TC-39 | POST /orders/{id}/buy-again | Customer A, old order with B1 × 1 and B2 × 1. B2 is hidden by admin (`active=false`). B1 is active with enough stock. Cart is empty. | No body | 200 | `added` has B1 (quantity 1). `skipped` has B2 with reason `BOOK_UNAVAILABLE`. `cart` contains only B1, and no 409 is returned because one book was added. | `BuyAgainRecommendationTest#buyAgainAddsTheAvailableBooksAndNamesTheOnesThatAreNot` |
| TC-40 | GET /recommendations | Customer A has a `CONFIRMED` order with B1 (category C1). Active books B2 and B3 are also in C1, and B3 has more `copiesSold` than B2. | `?page=1&size=20` with A's token | 200 | B1 is not in `items`. B2 and B3 are returned, with B3 first (`copiesSold` highest first). | `BuyAgainRecommendationTest#recommendationsComeFromTheCategoriesOfBoughtBooksWithoutThoseBooks` |

## Notes for running these tests

- **Time control (TC-35, TC-36):** use the injectable clock, or set `confirmedAt` in the test data.
- **Payment status after cancel (TC-35, TC-36, TC-38):** the API does not return it, so check
  `REFUNDED` and `refundedAt` in the database.
- **Stock, points and copies sold:** read them from the API where possible, otherwise from the
  database.
- **TC-34:** only check that exactly one payment succeeds and the other gets 409. Either customer
  can win.

## Review against `docs/openapi.yaml` (Step 8)

No test case contradicts `docs/openapi.yaml`. Every expected status and code is listed in the spec for that endpoint.
Points where the spec or the case leaves room, and how the automated test treats them:

- **TC-21, TC-25:** the totals `224.00 − D` and `174.00 − D` are right only while the discount D plus the points
  is not more than the amount due. The spec caps them (total never below 0.00). The tests use D = 30.
- **TC-26:** the spec does not say which error wins when the cart is empty and the address is also unknown (409 or 404).
  The case uses a real address, so there is no conflict. The API checks the address first (404).
- **TC-18:** the message `must be 1 or more` is only an example in the spec (`BadRequest` response). The API now uses
  exactly that text for `quantity`.
- **TC-03:** the case only asks for 400. For an extra field the API answers code `BAD_REQUEST` with no `details`;
  the spec now shows this answer as a second example of the 400 response.
- **TC-33:** the stock is made short by a direct database update in `PaymentTest`, not by another customer's payment.
  The result checked is the same. The race itself is TC-34.
- **TC-35 to TC-38:** time comes from the injected `Clock`; the payment status is read from the database.
