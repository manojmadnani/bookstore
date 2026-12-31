package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.OrderCreate;
import com.bookworm.bookstore.dto.OrderPage;
import com.bookworm.bookstore.dto.OrderResponse;
import com.bookworm.bookstore.entity.Address;
import com.bookworm.bookstore.entity.CartItem;
import com.bookworm.bookstore.entity.Order;
import com.bookworm.bookstore.entity.OrderItem;
import com.bookworm.bookstore.entity.OrderStatus;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.AddressRepository;
import com.bookworm.bookstore.repository.OrderRepository;
import com.bookworm.bookstore.service.CheckoutService.Calculation;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method works only on the orders of the user whose id is passed in. */
@Service
@Transactional
public class OrderService {

    private final OrderRepository orders;
    private final AddressRepository addresses;
    private final CheckoutService checkout;

    public OrderService(OrderRepository orders, AddressRepository addresses, CheckoutService checkout) {
        this.orders = orders;
        this.addresses = addresses;
        this.checkout = checkout;
    }

    /**
     * Makes a PENDING_PAYMENT order with its own copy of the address, the titles and the prices.
     * Stock, gift points and the cart are not changed here; that happens when the payment succeeds.
     */
    public OrderResponse create(Long userId, OrderCreate request) {
        Address address = addresses.findByIdAndUserId(request.addressId(), userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "No address with this id."));
        Calculation c = checkout.calculate(userId, request.couponCode(), request.pointsToUse());

        Order order = new Order();
        order.setUser(c.user());
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setShipFirstName(address.getFirstName());
        order.setShipLastName(address.getLastName());
        order.setShipEmail(address.getEmail());
        order.setShipPhone(address.getPhoneCountryCode() + address.getPhoneNumber());
        order.setShipAddressLine(address.getAddressLine());
        order.setShipCity(address.getCity());
        order.setShipState(address.getState());
        order.setShipCountry(address.getCountry());
        order.setShipPinCode(address.getPinCode());
        order.setSubtotal(c.subtotal());
        order.setTax(c.tax());
        order.setDeliveryCharge(c.deliveryCharge());
        order.setCouponCode(c.couponCode());
        order.setDiscount(c.discount());
        order.setPointsUsed(c.pointsUsed());
        order.setTotal(c.total());
        order.setEstimatedDeliveryDate(c.estimatedDeliveryDate());
        for (CartItem line : c.lines()) {
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setBook(line.getBook());
            item.setTitle(line.getBook().getTitle());
            item.setUnitPrice(line.getBook().getPrice());
            item.setQuantity(line.getQuantity());
            order.getItems().add(item);
        }
        return OrderResponse.from(orders.save(order));
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public OrderPage list(Long userId, int page, int size) {
        return OrderPage.from(orders.findByUserId(userId, PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))));
    }

    /** An order of another user is treated as not found. */
    @Transactional(readOnly = true)
    public OrderResponse get(Long userId, Long id) {
        return OrderResponse.from(orders.findByIdAndUserId(id, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "No order with this id.")));
    }
}
