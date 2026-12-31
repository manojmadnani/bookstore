package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Address;

public record AddressResponse(Long id, String firstName, String lastName, String email, String phoneCountryCode,
        String phoneNumber, String addressLine, String city, String state, String country, String pinCode) {

    public static AddressResponse from(Address a) {
        return new AddressResponse(a.getId(), a.getFirstName(), a.getLastName(), a.getEmail(),
                a.getPhoneCountryCode(), a.getPhoneNumber(), a.getAddressLine(), a.getCity(), a.getState(),
                a.getCountry(), a.getPinCode());
    }
}
