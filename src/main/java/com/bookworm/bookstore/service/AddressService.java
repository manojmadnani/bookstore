package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.AddressInput;
import com.bookworm.bookstore.dto.AddressResponse;
import com.bookworm.bookstore.entity.Address;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.AddressRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method works only on the addresses of the user whose id is passed in. */
@Service
@Transactional
public class AddressService {

    private final AddressRepository addresses;
    private final UserRepository users;

    public AddressService(AddressRepository addresses, UserRepository users) {
        this.addresses = addresses;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(Long userId) {
        return addresses.findByUserIdOrderByIdAsc(userId).stream().map(AddressResponse::from).toList();
    }

    public AddressResponse create(Long userId, AddressInput input) {
        Address address = new Address();
        address.setUser(users.getReferenceById(userId));
        apply(address, input);
        return AddressResponse.from(addresses.save(address));
    }

    public AddressResponse update(Long userId, Long id, AddressInput input) {
        Address address = find(userId, id);
        apply(address, input);
        return AddressResponse.from(address);
    }

    /** Old orders are not affected: they keep their own copy of the address. */
    public void delete(Long userId, Long id) {
        addresses.delete(find(userId, id));
    }

    /** An address of another user is treated as not found. */
    private Address find(Long userId, Long id) {
        return addresses.findByIdAndUserId(id, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "No address with this id."));
    }

    private static void apply(Address address, AddressInput input) {
        address.setFirstName(input.firstName().trim());
        address.setLastName(input.lastName().trim());
        address.setEmail(input.email().trim());
        address.setPhoneCountryCode(input.phoneCountryCode());
        address.setPhoneNumber(input.phoneNumber());
        address.setAddressLine(input.addressLine().trim());
        address.setCity(input.city().trim());
        address.setState(input.state().trim());
        address.setCountry(input.country().trim());
        address.setPinCode(input.pinCode());
    }
}
