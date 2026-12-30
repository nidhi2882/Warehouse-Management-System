package com.storesync.product;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "customers")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 150)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(name = "shipping_address", length = 255)
    private String shippingAddress;

    @Column(length = 80)
    private String city;

    @Column(length = 50)
    private String source;

    public Customer(
            String name,
            String email,
            String phone,
            String shippingAddress,
            String city,
            String source
    ) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.shippingAddress = shippingAddress;
        this.city = city;
        this.source = source;
    }
}
